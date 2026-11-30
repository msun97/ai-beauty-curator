package com.aibeauty.api.compat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.VerifiedEmails;
import com.aibeauty.api.compat.application.BreakdownSnapshot;
import com.aibeauty.api.compat.application.ProfileSnapshot;
import com.aibeauty.api.compat.application.RecommendationReplayer;
import com.aibeauty.api.compat.application.RecommendationStore;
import com.aibeauty.api.compat.application.SavedRecommendation;
import com.aibeauty.api.compat.application.ScoringInputLoader;
import com.aibeauty.api.compat.application.ScoringRuleReader;
import com.aibeauty.api.compat.domain.Badge;
import com.aibeauty.api.compat.domain.CompatResult;
import com.aibeauty.api.compat.domain.CompatibilityScorer;
import com.aibeauty.api.compat.domain.ExclusionPolicy;
import com.aibeauty.api.compat.domain.ExclusionReason;
import com.aibeauty.api.compat.domain.ExclusionResult;
import com.aibeauty.api.compat.domain.ProductFacts;
import com.aibeauty.api.compat.domain.ScoringProfile;
import com.aibeauty.api.compat.domain.ScoringRule;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;

import jakarta.servlet.http.Cookie;

/** 추천 결과·근거 저장, 조회, 재현 확인, 보관 정책 (docs/scoring.md 저장과 재현) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RecommendationStoreIntegrationTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	RecommendationStore store;

	@Autowired
	RecommendationReplayer replayer;

	@Autowired
	ScoringRuleReader ruleReader;

	@Autowired
	ScoringInputLoader loader;

	@MockitoBean
	AuthMailSender mailSender;

	/** 테스트 회원 한 명: 건성·건조, 예산 1~3만, 기피 성분 1개 + 상품 3개(잘 맞음, 기피 포함, 데이터 부족) */
	record Fixture(long userId, Cookie access, long good, long avoided, long partial, long avoidedIngredient) {
	}

	@Test
	@DisplayName("저장 후 다시 읽으면 규칙 버전·프로필 사본·제외 안내·순위별 점수와 근거가 그대로")
	void saveAndFind() throws Exception {
		Fixture f = fixture();
		Run run = recommend(f.userId());

		long id = store.save(f.userId(), null, run.rule(), run.profile(), run.exclusion(), run.ranked());
		SavedRecommendation saved = store.find(f.userId(), id).orElseThrow();

		assertThat(saved.ruleVersion()).isEqualTo("v1.0");
		assertThat(saved.categoryId()).isNull();
		assertThat(saved.profile()).isEqualTo(ProfileSnapshot.from(run.profile()));
		assertThat(saved.exclusion()).containsEntry(ExclusionReason.AVOIDED_INGREDIENT, 1)
			.containsEntry(ExclusionReason.INSUFFICIENT_DATA, 1)
			.containsEntry(ExclusionReason.NOT_INTERESTED, 0);
		assertThat(saved.exclusionMessages()).containsExactly("기피 성분이 포함된 제품 1개를 제외했어요",
				"성분 정보가 부족한 제품 1개는 추천하지 않았어요");
		assertThat(jdbc.queryForObject("SELECT excluded_count FROM recommendations WHERE id = ?", Integer.class, id)).isEqualTo(2);

		assertThat(saved.items()).hasSize(1);
		SavedRecommendation.Item item = saved.items().getFirst();
		CompatResult expected = run.ranked().getFirst();
		assertThat(item.rank()).isEqualTo(1);
		assertThat(item.productId()).isEqualTo(f.good());
		assertThat(item.badge()).isEqualTo(Badge.GOOD);
		assertThat(item.totalScore()).isEqualTo(expected.totalScore());
		assertThat(item.breakdown()).isEqualTo(BreakdownSnapshot.from(expected));
	}

	@Test
	@DisplayName("남의 추천은 '없음'으로, 최근 추천은 카테고리별·전체를 구분해 찾는다")
	void ownershipAndLatest() throws Exception {
		Fixture f = fixture();
		Fixture other = fixture();
		Run run = recommend(f.userId());
		long toner = jdbc.queryForObject("SELECT id FROM categories WHERE code = 'TONER'", Long.class);

		long all = store.save(f.userId(), null, run.rule(), run.profile(), run.exclusion(), run.ranked());
		long byCategory = store.save(f.userId(), toner, run.rule(), run.profile(), run.exclusion(), run.ranked());

		assertThat(store.find(other.userId(), all)).isEmpty();
		assertThat(store.findLatest(f.userId(), null).orElseThrow().id()).isEqualTo(all);
		assertThat(store.findLatest(f.userId(), toner).orElseThrow().id()).isEqualTo(byCategory);
		assertThat(store.findLatest(other.userId(), null)).isEmpty();
	}

	@Test
	@DisplayName("재현 확인: 같은 상품 정보면 같은 결과, 상품 가격이 바뀌면 어떤 상품이 어떻게 달라졌는지 알려준다")
	void replay() throws Exception {
		Fixture f = fixture();
		Run run = recommend(f.userId());
		long id = store.save(f.userId(), null, run.rule(), run.profile(), run.exclusion(), run.ranked());
		SavedRecommendation saved = store.find(f.userId(), id).orElseThrow();

		assertThat(replayer.replay(saved).reproducible()).isTrue();

		// 예산(1~3만) 밖으로 가격이 바뀌면 가격 점수가 달라진다
		jdbc.update("UPDATE products SET price = 90000 WHERE id = ?", f.good());
		RecommendationReplayer.Report report = replayer.replay(saved);
		assertThat(report.reproducible()).isFalse();
		assertThat(report.differences()).singleElement().asString().startsWith("1위 상품 " + f.good() + ": 저장 ");
	}

	@Test
	@DisplayName(RecommendationStore.KEEP_PER_USER + "회분을 넘으면 오래된 추천부터 지운다 (상품 항목도 함께)")
	void retention() throws Exception {
		Fixture f = fixture();
		Run run = recommend(f.userId());
		long first = store.save(f.userId(), null, run.rule(), run.profile(), run.exclusion(), run.ranked());
		long second = store.save(f.userId(), null, run.rule(), run.profile(), run.exclusion(), run.ranked());
		long last = 0;
		for (int i = 0; i < RecommendationStore.KEEP_PER_USER; i++) {
			last = store.save(f.userId(), null, run.rule(), run.profile(), run.exclusion(), run.ranked());
		}

		assertThat(count("SELECT count(*) FROM recommendations WHERE user_id = ?", f.userId()))
			.isEqualTo(RecommendationStore.KEEP_PER_USER);
		assertThat(store.find(f.userId(), first)).isEmpty();
		assertThat(store.find(f.userId(), second)).isEmpty();
		assertThat(count("SELECT count(*) FROM recommendation_items WHERE recommendation_id IN (?, ?)", first, second)).isZero();
		assertThat(store.findLatest(f.userId(), null).orElseThrow().id()).isEqualTo(last);
	}

	@Test
	@DisplayName("점수를 못 낸 결과는 0점·확인 필요로 저장하고 근거에 이유를 남긴다")
	void noScore() throws Exception {
		Fixture f = fixture();
		Run run = recommend(f.userId());
		CompatResult noScore = new CompatResult(f.good(), Badge.CHECK, null, "판단할 정보가 적어 확인이 필요해요",
				run.ranked().getFirst().factors(), List.of(), List.of());
		long id = store.save(f.userId(), null, run.rule(), run.profile(), run.exclusion(), List.of(noScore));

		SavedRecommendation.Item item = store.find(f.userId(), id).orElseThrow().items().getFirst();
		assertThat(item.totalScore()).isZero();
		assertThat(item.badge()).isEqualTo(Badge.CHECK);
		assertThat(item.breakdown().reason()).isEqualTo("판단할 정보가 적어 확인이 필요해요");
	}

	@Test
	@DisplayName("피부 정보 동의를 철회하면 추천(프로필 사본 포함)도 지워지고, 탈퇴하면 모두 지워진다")
	void deletedWithConsentWithdrawalAndAccount() throws Exception {
		Fixture f = fixture();
		Run run = recommend(f.userId());
		store.save(f.userId(), null, run.rule(), run.profile(), run.exclusion(), run.ranked());

		mockMvc.perform(delete("/api/users/me/consents/skin-data").header("X-Requested-With", "fetch").cookie(f.access()))
			.andExpect(status().isOk());
		assertThat(count("SELECT count(*) FROM recommendations WHERE user_id = ?", f.userId())).isZero();

		// 다시 동의한 뒤 새 추천을 저장하고 탈퇴
		mockMvc.perform(put("/api/users/me/consents/skin-data").header("X-Requested-With", "fetch").cookie(f.access()))
			.andExpect(status().isOk());
		long id = store.save(f.userId(), null, run.rule(), run.profile(), run.exclusion(), run.ranked());
		mockMvc.perform(post("/api/users/me/withdrawal").contentType(MediaType.APPLICATION_JSON)
			.header("X-Requested-With", "fetch")
			.cookie(f.access())
			.content("{\"password\":\"password123\"}")).andExpect(status().isNoContent());
		assertThat(count("SELECT count(*) FROM recommendations WHERE id = ?", id)).isZero();
		assertThat(count("SELECT count(*) FROM recommendation_items WHERE recommendation_id = ?", id)).isZero();
	}

	// --- 추천 흐름 (추천 API가 할 일을 테스트에서 직접) ------------------------

	record Run(ScoringRule rule, ScoringProfile profile, ExclusionResult exclusion, List<CompatResult> ranked) {
	}

	Run recommend(long userId) {
		ScoringRule rule = ruleReader.active();
		ScoringProfile profile = loader.profile(userId).orElseThrow();
		List<Long> ids = jdbc.queryForList(
				"SELECT id FROM products WHERE name LIKE ? ORDER BY id", Long.class, "store-" + userId + "-%");
		Map<Long, ProductFacts> facts = loader.products(ids);
		ExclusionResult exclusion = ExclusionPolicy.apply(profile, facts.values(), loader.notInterested(userId));
		List<CompatResult> ranked = exclusion.candidates().stream()
			.map(p -> CompatibilityScorer.score(rule, profile, p))
			.sorted(Comparator.comparing((CompatResult r) -> r.totalScore() == null ? 0 : r.totalScore()).reversed())
			.toList();
		return new Run(rule, profile, exclusion, ranked);
	}

	// --- 테스트 데이터 ---------------------------------------------------------

	Fixture fixture() throws Exception {
		String email = "store-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
		Cookie access = mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getCookie(AuthCookies.ACCESS_TOKEN);
		long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);

		long water = ingredient("물");
		long avoidedIngredient = ingredient("기피");
		jdbc.update("""
				INSERT INTO user_skin_profiles (user_id, skin_type, is_sensitive, budget_min, budget_max, created_at, updated_at)
				VALUES (?, 'DRY', false, 10000, 30000, now(), now())
				""", userId);
		jdbc.update("INSERT INTO user_skin_concerns (user_id, concern_id) SELECT ?, id FROM skin_concerns WHERE code = 'DRYNESS'", userId);
		jdbc.update("INSERT INTO user_ingredient_preferences VALUES (?, ?, 'AVOIDED', now())", userId, avoidedIngredient);

		String prefix = "store-" + userId + "-";
		long good = product(prefix + "good", 20000, Set.of("DRY"), Set.of("DRYNESS"));
		jdbc.update("INSERT INTO product_ingredients VALUES (?, 1, ?, '정제수')", good, water);
		long avoided = product(prefix + "avoided", 20000, Set.of("DRY"), Set.of("DRYNESS"));
		jdbc.update("INSERT INTO product_ingredients VALUES (?, 1, ?, '정제수'), (?, 2, ?, '기피성분')", avoided, water, avoided,
				avoidedIngredient);
		long partial = product(prefix + "partial", 20000, Set.of("DRY"), Set.of("DRYNESS"));
		jdbc.update("INSERT INTO product_ingredients VALUES (?, 1, ?, '정제수'), (?, 2, NULL, '미확인')", partial, water, partial);
		return new Fixture(userId, access, good, avoided, partial, avoidedIngredient);
	}

	long ingredient(String name) {
		return jdbc.queryForObject(
				"INSERT INTO ingredients (standard_name, created_at, updated_at) VALUES (?, now(), now()) RETURNING id",
				Long.class, name + "-" + UUID.randomUUID());
	}

	long product(String name, int price, Set<String> skinTypes, Set<String> concerns) {
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "출처-" + UUID.randomUUID());
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"브랜드-" + UUID.randomUUID());
		long id = jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories WHERE code = 'TONER'), ?, ?, ?, 'COMPLETE', current_date, now(), now())
				RETURNING id
				""", Long.class, brand, source, name, price);
		skinTypes.forEach(t -> jdbc.update("INSERT INTO product_skin_types VALUES (?, ?)", id, t));
		concerns.forEach(c -> jdbc.update(
				"INSERT INTO product_concern_tags (product_id, concern_id) SELECT ?, id FROM skin_concerns WHERE code = ?", id, c));
		return id;
	}

	long count(String sql, Object... args) {
		return jdbc.queryForObject(sql, Long.class, args);
	}
}
