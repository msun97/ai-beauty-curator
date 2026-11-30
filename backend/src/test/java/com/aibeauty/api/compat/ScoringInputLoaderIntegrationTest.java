package com.aibeauty.api.compat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.compat.application.ScoringInputLoader;
import com.aibeauty.api.compat.domain.ProductFacts;
import com.aibeauty.api.compat.domain.ScoringProfile;
import com.aibeauty.api.product.domain.SkinType;

/** 궁합 계산 입력 불러오기 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ScoringInputLoaderIntegrationTest {

	@Autowired
	ScoringInputLoader loader;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	@DisplayName("프로필 사본: 타입·민감성·고민(이름 포함)·예산·선호/기피 성분, 프로필이 없으면 비어 있음")
	void profile() {
		long userId = user();
		assertThat(loader.profile(userId)).isEmpty();

		long avoided = ingredient("기피성분");
		long preferred = ingredient("선호성분");
		jdbc.update("""
				INSERT INTO user_skin_profiles (user_id, skin_type, is_sensitive, budget_min, budget_max, created_at, updated_at)
				VALUES (?, 'DRY', true, 10000, 30000, now(), now())
				""", userId);
		jdbc.update("INSERT INTO user_skin_concerns (user_id, concern_id) SELECT ?, id FROM skin_concerns WHERE code IN ('DRYNESS', 'PORE')", userId);
		jdbc.update("INSERT INTO user_ingredient_preferences VALUES (?, ?, 'AVOIDED', now())", userId, avoided);
		jdbc.update("INSERT INTO user_ingredient_preferences VALUES (?, ?, 'PREFERRED', now())", userId, preferred);

		ScoringProfile profile = loader.profile(userId).orElseThrow();
		assertThat(profile.skinType()).isEqualTo(SkinType.DRY);
		assertThat(profile.sensitive()).isTrue();
		assertThat(profile.concerns()).containsEntry("DRYNESS", "건조").containsEntry("PORE", "모공").hasSize(2);
		assertThat(profile.budgetMin()).isEqualTo(10000);
		assertThat(profile.budgetMax()).isEqualTo(30000);
		assertThat(profile.avoided()).containsOnlyKeys(avoided);
		assertThat(profile.preferred()).containsOnlyKeys(preferred);
	}

	@Test
	@DisplayName("상품 정보: 태그·전성분·가격·데이터 상태를 묶어서, 요청 순서대로, 숨긴 상품은 빼고")
	void products() {
		long water = ingredient("물-" + UUID.randomUUID());
		long complete = product("완전", 20000, "COMPLETE", "ACTIVE");
		jdbc.update("INSERT INTO product_skin_types VALUES (?, 'DRY'), (?, 'NORMAL')", complete, complete);
		jdbc.update("INSERT INTO product_concern_tags (product_id, concern_id) SELECT ?, id FROM skin_concerns WHERE code = 'DRYNESS'", complete);
		jdbc.update("INSERT INTO product_ingredients VALUES (?, 1, ?, '정제수')", complete, water);

		long unmatched = product("미확인", null, "COMPLETE", "ACTIVE");
		jdbc.update("INSERT INTO product_ingredients VALUES (?, 1, ?, '정제수'), (?, 2, NULL, '알수없는성분')", unmatched, water, unmatched);
		long hidden = product("숨김", 1000, "COMPLETE", "HIDDEN");

		Map<Long, ProductFacts> facts = loader.products(List.of(unmatched, hidden, complete));

		assertThat(facts.keySet()).containsExactly(unmatched, complete);
		ProductFacts a = facts.get(complete);
		assertThat(a.skinTypes()).containsExactlyInAnyOrder(SkinType.DRY, SkinType.NORMAL);
		assertThat(a.concernCodes()).containsExactly("DRYNESS");
		assertThat(a.ingredients()).containsExactly(new ProductFacts.Line("정제수", water));
		assertThat(a.price()).isEqualTo(20000);
		assertThat(a.dataSufficient()).isTrue();
		assertThat(a.review()).isNull();

		ProductFacts b = facts.get(unmatched);
		assertThat(b.price()).isNull();
		assertThat(b.skinTypes()).isEmpty();
		assertThat(b.dataSufficient()).isFalse();
		assertThat(b.ingredients().get(1).ingredientId()).isNull();
	}

	@Test
	@DisplayName("관심 없어요를 누른 상품만 (관심 있어요는 빼고, 다른 회원 것은 섞이지 않음)")
	void notInterested() {
		long userId = user();
		long other = user();
		long a = product("관심없음", 1000, "COMPLETE", "ACTIVE");
		long b = product("관심있음", 1000, "COMPLETE", "ACTIVE");
		String sql = "INSERT INTO recommendation_feedbacks (user_id, product_id, feedback, created_at) VALUES (?, ?, ?, now())";
		jdbc.update(sql, userId, a, "NOT_INTERESTED");
		jdbc.update(sql, userId, b, "INTERESTED");
		jdbc.update(sql, other, b, "NOT_INTERESTED");

		assertThat(loader.notInterested(userId)).containsExactly(a);
	}

	private long user() {
		return jdbc.queryForObject("""
				INSERT INTO users (email, password_hash, nickname, actor_key, password_changed_at, created_at, updated_at)
				VALUES (?, 'hash', '테스터', ?, now(), now(), now()) RETURNING id
				""", Long.class, "score-" + UUID.randomUUID() + "@example.com", UUID.randomUUID());
	}

	private long ingredient(String name) {
		return jdbc.queryForObject(
				"INSERT INTO ingredients (standard_name, created_at, updated_at) VALUES (?, now(), now()) RETURNING id",
				Long.class, name + "-" + UUID.randomUUID());
	}

	private long product(String name, Integer price, String ingredientStatus, String status) {
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "출처-" + UUID.randomUUID());
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"브랜드-" + UUID.randomUUID());
		return jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status, status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories WHERE code = 'TONER'), ?, ?, ?, ?, ?, current_date, now(), now())
				RETURNING id
				""", Long.class, brand, source, name, price, ingredientStatus, status);
	}
}
