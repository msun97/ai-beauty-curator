package com.aibeauty.api.compat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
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
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/**
 * 추천 피드백 API (FR-REC-04·06, docs/scoring.md 7장 피드백).
 * 테스트 DB에는 다른 테스트가 만든 상품도 섞여 있어, 이 테스트가 만든 상품의 포함 여부만 확인한다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RecommendationFeedbackApiIntegrationTest {

	private static final String PATH = "/api/users/me/recommendation-feedbacks";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("관심 없어요를 누르면 다음 추천부터 빠지고 안내되며, 저장된 추천은 그대로, 취소하면 다시 추천된다")
	void notInterestedExcludedUntilCancelled() throws Exception {
		long product = product("SERUM");
		Cookie member = member();

		String first = recommend(member).andReturn().getResponse().getContentAsString();
		long recommendationId = ((Number) JsonPath.read(first, "$.id")).longValue();
		assertThat(productIds(first)).contains(product);

		give(member, product, "NOT_INTERESTED", recommendationId).andExpect(status().isOk())
			.andExpect(jsonPath("$.productId").value(product))
			.andExpect(jsonPath("$.feedback").value("NOT_INTERESTED"));

		// 저장된 추천은 고치지 않고, 프로필이 바뀐 것으로 보지도 않는다
		String latest = mockMvc.perform(get("/api/users/me/recommendations/latest").param("category", "SERUM").cookie(member))
			.andExpect(jsonPath("$.profileChanged").value(false))
			.andReturn().getResponse().getContentAsString();
		assertThat(productIds(latest)).contains(product);

		String second = recommend(member).andReturn().getResponse().getContentAsString();
		assertThat(productIds(second)).doesNotContain(product);
		assertThat((Integer) JsonPath.read(second, "$.exclusion.counts.NOT_INTERESTED")).isEqualTo(1);
		assertThat((List<String>) JsonPath.read(second, "$.exclusion.messages"))
			.contains("관심 없어요 표시한 제품 1개를 제외했어요");

		mockMvc.perform(withCsrf(delete(PATH + "/" + product), member)).andExpect(status().isNoContent());
		// 없어도 결과는 같다
		mockMvc.perform(withCsrf(delete(PATH + "/" + product), member)).andExpect(status().isNoContent());
		assertThat(productIds(recommend(member).andReturn().getResponse().getContentAsString())).contains(product);
	}

	@Test
	@DisplayName("같은 피드백을 다시 남기면 시각 그대로, 반대로 바꾸면 바뀌고, 목록은 최근 것부터·종류별로 상품 카드와 함께")
	void changeAndList() throws Exception {
		long liked = product("TONER");
		long disliked = product("TONER");
		Cookie member = member();

		String created = give(member, liked, "INTERESTED", null).andReturn().getResponse().getContentAsString();
		String again = give(member, liked, "INTERESTED", null).andReturn().getResponse().getContentAsString();
		assertThat((String) JsonPath.read(again, "$.createdAt")).isEqualTo(JsonPath.read(created, "$.createdAt"));

		give(member, disliked, "INTERESTED", null);
		give(member, disliked, "NOT_INTERESTED", null).andExpect(jsonPath("$.feedback").value("NOT_INTERESTED"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM recommendation_feedbacks WHERE product_id = ?", Integer.class,
				disliked)).isEqualTo(1);

		mockMvc.perform(get(PATH).cookie(member))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.items[0].product.id").value(disliked))
			.andExpect(jsonPath("$.items[0].product.categoryCode").value("TONER"))
			.andExpect(jsonPath("$.items[0].feedback").value("NOT_INTERESTED"))
			.andExpect(jsonPath("$.items[1].product.id").value(liked))
			.andExpect(jsonPath("$.hasNext").value(false));
		mockMvc.perform(get(PATH).param("feedback", "NOT_INTERESTED").cookie(member))
			.andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.items[0].product.id").value(disliked));
		mockMvc.perform(get(PATH).param("size", "1").cookie(member))
			.andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.hasNext").value(true));
		mockMvc.perform(get(PATH).param("feedback", "BORING").cookie(member)).andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("추천 ID는 본인 추천에 그 상품이 있을 때만 항목에 연결하고, 아니면 연결 없이 저장한다")
	void linksOwnRecommendationItemOnly() throws Exception {
		long product = product("CREAM");
		Cookie owner = member();
		Cookie other = member();
		long ownerRecommendation = ((Number) JsonPath
			.read(recommend(owner).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
		long otherRecommendation = ((Number) JsonPath
			.read(recommend(other).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
		long expectedItem = jdbc.queryForObject(
				"SELECT id FROM recommendation_items WHERE recommendation_id = ? AND product_id = ?", Long.class,
				ownerRecommendation, product);

		give(owner, product, "INTERESTED", ownerRecommendation)
			.andExpect(jsonPath("$.recommendationItemId").value(expectedItem));
		give(other, product, "INTERESTED", ownerRecommendation).andExpect(status().isOk())
			.andExpect(jsonPath("$.recommendationItemId").doesNotExist());

		// 추천받은 뒤에 생겨 그 추천에 없는 상품
		long notRecommended = product("CREAM");
		give(other, notRecommended, "INTERESTED", otherRecommendation)
			.andExpect(jsonPath("$.recommendationItemId").doesNotExist());
	}

	@Test
	@DisplayName("추천 응답의 항목마다 지금 남아 있는 피드백이 붙는다 (추천을 만든 뒤 남긴 것도, 취소하면 사라진다)")
	void itemsCarryCurrentFeedback() throws Exception {
		long liked = product("CLEANSING");
		long plain = product("CLEANSING");
		Cookie member = member();
		long recommendationId = ((Number) JsonPath
			.read(recommend(member).andReturn().getResponse().getContentAsString(), "$.id")).longValue();

		give(member, liked, "INTERESTED", recommendationId);
		String body = mockMvc.perform(get("/api/users/me/recommendations/" + recommendationId).cookie(member))
			.andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();
		assertThat((List<String>) JsonPath.read(body, "$.items[?(@.product.id == " + liked + ")].feedback"))
			.containsExactly("INTERESTED");
		assertThat((List<Object>) JsonPath.read(body, "$.items[?(@.product.id == " + plain + ")].feedback"))
			.containsExactly((Object) null);

		mockMvc.perform(withCsrf(delete(PATH + "/" + liked), member)).andExpect(status().isNoContent());
		String after = mockMvc.perform(get("/api/users/me/recommendations/" + recommendationId).cookie(member))
			.andReturn().getResponse().getContentAsString();
		assertThat((List<Object>) JsonPath.read(after, "$.items[?(@.product.id == " + liked + ")].feedback"))
			.containsExactly((Object) null);
	}

	@Test
	@DisplayName("없거나 숨긴 상품은 404, 고르지 않으면 400, 그 뒤 숨겨진 상품은 목록에서 빠진다")
	void productMustBeActive() throws Exception {
		long product = product("MASK");
		long hidden = product("MASK");
		jdbc.update("UPDATE products SET status = 'HIDDEN' WHERE id = ?", hidden);
		Cookie member = member();

		give(member, hidden, "INTERESTED", null).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
		give(member, Long.MAX_VALUE, "INTERESTED", null).andExpect(status().isNotFound());
		mockMvc.perform(withCsrf(put(PATH + "/" + product), member).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest());

		give(member, product, "NOT_INTERESTED", null).andExpect(status().isOk());
		jdbc.update("UPDATE products SET status = 'HIDDEN' WHERE id = ?", product);
		mockMvc.perform(get(PATH).cookie(member)).andExpect(jsonPath("$.items.length()").value(0));
	}

	@Test
	@DisplayName("피부 정보 동의를 철회해도 피드백을 남길 수 있고, 남긴 피드백은 지워지지 않는다")
	void notSkinData() throws Exception {
		long kept = product("SUNCARE");
		long later = product("SUNCARE");
		Cookie member = member();
		give(member, kept, "NOT_INTERESTED", null);

		mockMvc.perform(withCsrf(delete("/api/users/me/consents/skin-data"), member)).andExpect(status().isOk());
		give(member, later, "INTERESTED", null).andExpect(status().isOk());
		mockMvc.perform(get(PATH).cookie(member)).andExpect(jsonPath("$.items.length()").value(2));
	}

	@Test
	@DisplayName("로그인하지 않았으면 401, CSRF 헤더 없이 남기면 403")
	void requiresLoginAndCsrf() throws Exception {
		long product = product("TONER");
		mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
		Cookie member = member();
		mockMvc.perform(put(PATH + "/" + product).cookie(member).contentType(MediaType.APPLICATION_JSON)
			.content("{\"feedback\":\"INTERESTED\"}")).andExpect(status().isForbidden());
	}

	// --- 도움 함수 ---------------------------------------------------------------

	ResultActions give(Cookie member, long productId, String feedback, Long recommendationId) throws Exception {
		String body = "{\"feedback\":\"" + feedback + "\""
				+ (recommendationId == null ? "" : ",\"recommendationId\":" + recommendationId) + "}";
		return mockMvc.perform(withCsrf(put(PATH + "/" + productId), member).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	/** 이 테스트의 상품은 모두 한 카테고리 안에서 확인하도록, 만든 상품의 카테고리로 추천받는다 */
	String lastCategory;

	ResultActions recommend(Cookie member) throws Exception {
		return mockMvc.perform(withCsrf(post("/api/users/me/recommendations"), member).param("category", lastCategory))
			.andExpect(status().isCreated());
	}

	static List<Long> productIds(String body) {
		List<Number> ids = JsonPath.read(body, "$.items[*].product.id");
		return ids.stream().map(Number::longValue).toList();
	}

	Cookie member() throws Exception {
		String email = "fb-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
		Cookie access = mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getCookie(AuthCookies.ACCESS_TOKEN);
		mockMvc.perform(withCsrf(put("/api/users/me/skin-profile"), access).contentType(MediaType.APPLICATION_JSON)
			.content("{\"skinType\":\"DRY\",\"sensitive\":false,\"concerns\":[\"DRYNESS\"],"
					+ "\"budgetMin\":10000,\"budgetMax\":30000}"))
			.andExpect(status().isOk());
		mockMvc.perform(withCsrf(put("/api/users/me/ingredient-preferences/" + favorite()), access)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"type\":\"PREFERRED\"}")).andExpect(status().isOk());
		return access;
	}

	static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder, Cookie member) {
		return builder.header("X-Requested-With", "fetch").cookie(member);
	}

	/** 이 테스트 상품에만 든 성분. 회원이 선호 성분으로 등록해, 다른 테스트가 만든 상품보다 늘 위에 오게 한다 (상위 20개) */
	Long favorite;

	long favorite() {
		if (favorite == null) {
			favorite = jdbc.queryForObject(
					"INSERT INTO ingredients (standard_name, created_at, updated_at) VALUES (?, now(), now()) RETURNING id",
					Long.class, "선호-" + UUID.randomUUID());
		}
		return favorite;
	}

	/** 건성·건조에 잘 맞고 선호 성분이 든, 성분 정보가 완전한 상품 */
	long product(String category) {
		lastCategory = category;
		long ingredient = favorite();
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "출처-" + UUID.randomUUID());
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"브랜드-" + UUID.randomUUID());
		long id = jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories WHERE code = ?), ?, ?, 20000, 'COMPLETE', current_date, now(), now())
				RETURNING id
				""", Long.class, brand, category, source, "피드백-" + UUID.randomUUID());
		jdbc.update("INSERT INTO product_skin_types VALUES (?, 'DRY')", id);
		jdbc.update("INSERT INTO product_concern_tags (product_id, concern_id) SELECT ?, id FROM skin_concerns WHERE code = 'DRYNESS'",
				id);
		jdbc.update("INSERT INTO product_ingredients VALUES (?, 1, ?, '정제수')", id, ingredient);
		return id;
	}
}
