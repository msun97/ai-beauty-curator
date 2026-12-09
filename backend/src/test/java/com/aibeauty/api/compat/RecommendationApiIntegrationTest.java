package com.aibeauty.api.compat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.VerifiedEmails;
import com.aibeauty.api.compat.application.RecommendationService;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/**
 * 개인화 추천 API (FR-REC-03·04·07·09, FIX-013).
 * 테스트 DB에는 다른 테스트가 만든 상품도 섞여 있어, 이 테스트가 만든 상품끼리의 순서·포함 여부를 확인한다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RecommendationApiIntegrationTest {

	private static final String PATH = "/api/users/me/recommendations";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("건성·건조 회원과 지성·유분 회원은 같은 상품에서 순서가 반대, 기피 성분·데이터 부족 상품은 빠지고 안내된다")
	void personalizedOrderAndExclusion() throws Exception {
		long water = ingredient("물");
		long fragrance = ingredient("향료");
		long dry = product("SERUM", 20000, Set.of("DRY"), Set.of("DRYNESS"), water);
		long oily = product("SERUM", 20000, Set.of("OILY"), Set.of("OILINESS"), water);
		long withFragrance = product("SERUM", 20000, Set.of("DRY"), Set.of("DRYNESS"), water, fragrance);
		long partial = product("SERUM", 20000, Set.of("DRY"), Set.of("DRYNESS"), water, null);

		Cookie harin = member("DRY", "DRYNESS");
		register(harin, fragrance, "AVOIDED");
		Cookie seoyeon = member("OILY", "OILINESS");

		String harinBody = recommend(harin, "SERUM").andExpect(status().isCreated())
			.andExpect(jsonPath("$.ruleVersion").value("v1.0"))
			.andExpect(jsonPath("$.profileChanged").value(false))
			.andExpect(jsonPath("$.disclaimer").value(
					"정보 기반 적합도이며 효능이나 안전성을 보장하지 않습니다. 피부 반응은 개인마다 다를 수 있습니다."))
			.andExpect(jsonPath("$.category.code").value("SERUM"))
			.andReturn().getResponse().getContentAsString();
		List<Long> harinIds = productIds(harinBody);
		assertThat(harinIds).contains(dry, oily).doesNotContain(withFragrance, partial);
		assertThat(harinIds.indexOf(dry)).isLessThan(harinIds.indexOf(oily));
		assertThat((List<String>) JsonPath.read(harinBody, "$.exclusion.messages"))
			.anyMatch(m -> m.startsWith("기피 성분이 포함된 제품"))
			.anyMatch(m -> m.startsWith("성분 정보가 부족한 제품"));
		assertThat((Integer) JsonPath.read(harinBody, "$.exclusion.counts.AVOIDED_INGREDIENT")).isGreaterThanOrEqualTo(1);

		// 1위 상품 카드·배지·근거
		int dryIndex = harinIds.indexOf(dry);
		assertThat((String) JsonPath.read(harinBody, "$.items[" + dryIndex + "].badge.code")).isEqualTo("GOOD");
		assertThat((String) JsonPath.read(harinBody, "$.items[" + dryIndex + "].badge.label")).isEqualTo("잘 맞아요");
		assertThat((String) JsonPath.read(harinBody, "$.items[" + dryIndex + "].reason"))
			.isEqualTo("선택하신 고민(건조)과 관련된 특징을 내세운 제품이에요");
		assertThat((List<?>) JsonPath.read(harinBody, "$.items[" + dryIndex + "].factors")).hasSize(5);
		assertThat((String) JsonPath.read(harinBody, "$.items[" + dryIndex + "].product.categoryCode")).isEqualTo("SERUM");

		List<Long> seoyeonIds = productIds(recommend(seoyeon, "SERUM").andReturn().getResponse().getContentAsString());
		assertThat(seoyeonIds).contains(dry, oily, withFragrance).doesNotContain(partial);
		assertThat(seoyeonIds.indexOf(oily)).isLessThan(seoyeonIds.indexOf(dry));
	}

	@Test
	@DisplayName("카테고리를 정하면 그 카테고리 상품만, 없는 카테고리 코드는 400, 최대 " + RecommendationService.LIMIT + "개")
	void categoryAndLimit() throws Exception {
		long water = ingredient("물");
		for (int i = 0; i < RecommendationService.LIMIT + 5; i++) {
			product("MASK", 20000, Set.of("DRY"), Set.of("DRYNESS"), water);
		}
		Cookie member = member("DRY", "DRYNESS");

		String body = recommend(member, "MASK").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		List<String> categories = JsonPath.read(body, "$.items[*].product.categoryCode");
		assertThat(categories).hasSize(RecommendationService.LIMIT).containsOnly("MASK");
		List<Integer> ranks = JsonPath.read(body, "$.items[*].rank");
		assertThat(ranks.getFirst()).isEqualTo(1);

		recommend(member, "LIPSTICK").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	@DisplayName("점수가 같으면 상품 ID 순 (늘 같은 순서)")
	void tieBreakByProductId() throws Exception {
		long water = ingredient("물");
		long first = product("CLEANSING", 20000, Set.of("DRY"), Set.of("DRYNESS"), water);
		long second = product("CLEANSING", 20000, Set.of("DRY"), Set.of("DRYNESS"), water);
		Cookie member = member("DRY", "DRYNESS");

		List<Long> ids = productIds(recommend(member, "CLEANSING").andReturn().getResponse().getContentAsString());
		assertThat(ids.indexOf(first)).isLessThan(ids.indexOf(second));
		List<Long> again = productIds(recommend(member, "CLEANSING").andReturn().getResponse().getContentAsString());
		assertThat(again).isEqualTo(ids);
	}

	@Test
	@DisplayName("최근 결과: 없으면 404, 계산 후에는 같은 결과, 프로필을 바꾸거나 기피 성분을 빼면 profileChanged")
	void latestAndProfileChanged() throws Exception {
		long water = ingredient("물");
		long fragrance = ingredient("향료");
		product("TONER", 20000, Set.of("DRY"), Set.of("DRYNESS"), water);
		Cookie member = member("DRY", "DRYNESS");

		mockMvc.perform(get(PATH + "/latest").cookie(member)).andExpect(status().isNotFound());

		String body = recommend(member, null).andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(body, "$.id")).longValue();
		mockMvc.perform(get(PATH + "/latest").cookie(member))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id))
			.andExpect(jsonPath("$.category").doesNotExist())
			.andExpect(jsonPath("$.profileChanged").value(false));
		// 카테고리별 최근 결과는 따로
		mockMvc.perform(get(PATH + "/latest").param("category", "TONER").cookie(member)).andExpect(status().isNotFound());

		saveProfile(member, "OILY", "OILINESS");
		mockMvc.perform(get(PATH + "/latest").cookie(member)).andExpect(jsonPath("$.profileChanged").value(true));

		// 새로 계산한 뒤 기피 성분을 등록했다 빼도 바뀐 것으로 본다
		register(member, fragrance, "AVOIDED");
		recommend(member, null);
		mockMvc.perform(withCsrf(delete("/api/users/me/ingredient-preferences/" + fragrance), member)).andExpect(status().isOk());
		mockMvc.perform(get(PATH + "/latest").cookie(member)).andExpect(jsonPath("$.profileChanged").value(true));
	}

	@Test
	@DisplayName("특정 결과는 본인 것만 (남의 추천 ID는 404)")
	void findOwnOnly() throws Exception {
		product("TONER", 20000, Set.of("DRY"), Set.of("DRYNESS"), ingredient("물"));
		Cookie owner = member("DRY", "DRYNESS");
		Cookie other = member("DRY", "DRYNESS");
		long id = ((Number) JsonPath.read(recommend(owner, null).andReturn().getResponse().getContentAsString(), "$.id"))
			.longValue();

		mockMvc.perform(get(PATH + "/" + id).cookie(owner)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
		mockMvc.perform(get(PATH + "/" + id).cookie(other)).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("피부 정보 동의를 철회했으면 계산·다시 보기 모두 403 SKIN_DATA_CONSENT_REQUIRED, 프로필이 없으면 404")
	void consentAndProfileRequired() throws Exception {
		Cookie member = member("DRY", "DRYNESS");
		recommend(member, null).andExpect(status().isCreated());

		mockMvc.perform(withCsrf(delete("/api/users/me/consents/skin-data"), member)).andExpect(status().isOk());
		recommend(member, null).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("SKIN_DATA_CONSENT_REQUIRED"));
		mockMvc.perform(get(PATH + "/latest").cookie(member)).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("SKIN_DATA_CONSENT_REQUIRED"));

		// 다시 동의했지만 철회 때 프로필이 지워졌으므로 프로필 없음
		mockMvc.perform(withCsrf(put("/api/users/me/consents/skin-data"), member)).andExpect(status().isOk());
		recommend(member, null).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SKIN_PROFILE_NOT_FOUND"));
	}

	@Test
	@DisplayName("로그인하지 않았으면 401, CSRF 헤더 없이 계산하면 403")
	void requiresLoginAndCsrf() throws Exception {
		mockMvc.perform(get(PATH + "/latest")).andExpect(status().isUnauthorized());
		Cookie member = member("DRY", "DRYNESS");
		mockMvc.perform(post(PATH).cookie(member)).andExpect(status().isForbidden());
	}

	// --- 도움 함수 ---------------------------------------------------------------

	ResultActions recommend(Cookie member, String category) throws Exception {
		MockHttpServletRequestBuilder request = withCsrf(post(PATH), member);
		if (category != null) request.param("category", category);
		return mockMvc.perform(request);
	}

	static List<Long> productIds(String body) {
		List<Number> ids = JsonPath.read(body, "$.items[*].product.id");
		return ids.stream().map(Number::longValue).toList();
	}

	Cookie member(String skinType, String concern) throws Exception {
		String email = "rec-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
		Cookie access = mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getCookie(AuthCookies.ACCESS_TOKEN);
		saveProfile(access, skinType, concern);
		return access;
	}

	void saveProfile(Cookie member, String skinType, String concern) throws Exception {
		mockMvc.perform(withCsrf(put("/api/users/me/skin-profile"), member).contentType(MediaType.APPLICATION_JSON)
			.content("{\"skinType\":\"" + skinType + "\",\"sensitive\":false,\"concerns\":[\"" + concern + "\"],"
					+ "\"budgetMin\":10000,\"budgetMax\":30000}"))
			.andExpect(status().isOk());
	}

	void register(Cookie member, long ingredientId, String type) throws Exception {
		mockMvc.perform(withCsrf(put("/api/users/me/ingredient-preferences/" + ingredientId), member)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"type\":\"" + type + "\"}")).andExpect(status().isOk());
	}

	static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder, Cookie member) {
		return builder.header("X-Requested-With", "fetch").cookie(member);
	}

	long ingredient(String name) {
		return jdbc.queryForObject(
				"INSERT INTO ingredients (standard_name, created_at, updated_at) VALUES (?, now(), now()) RETURNING id",
				Long.class, name + "-" + UUID.randomUUID());
	}

	/** ingredientIds에 null을 넣으면 확인 안 된 성분 한 줄 (데이터 부족) */
	long product(String category, int price, Set<String> skinTypes, Set<String> concerns, Long... ingredientIds) {
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "출처-" + UUID.randomUUID());
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"브랜드-" + UUID.randomUUID());
		long id = jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories WHERE code = ?), ?, ?, ?, 'COMPLETE', current_date, now(), now())
				RETURNING id
				""", Long.class, brand, category, source, "추천-" + UUID.randomUUID(), price);
		skinTypes.forEach(t -> jdbc.update("INSERT INTO product_skin_types VALUES (?, ?)", id, t));
		concerns.forEach(c -> jdbc.update(
				"INSERT INTO product_concern_tags (product_id, concern_id) SELECT ?, id FROM skin_concerns WHERE code = ?", id, c));
		List<Long> lines = Arrays.asList(ingredientIds);
		for (int i = 0; i < lines.size(); i++) {
			Long ingredientId = lines.get(i);
			jdbc.update("INSERT INTO product_ingredients VALUES (?, ?, ?, ?)", id, i + 1, ingredientId,
					ingredientId == null ? "확인안된성분" : "성분" + (i + 1));
		}
		return id;
	}
}
