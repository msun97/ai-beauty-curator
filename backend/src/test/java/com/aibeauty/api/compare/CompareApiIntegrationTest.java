package com.aibeauty.api.compare;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

import jakarta.servlet.http.Cookie;

/** 비교 화면 API (FR-CMP-02). 이 테스트가 만든 상품·성분만 쓴다 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CompareApiIntegrationTest {

	private static final String PATH = "/api/compare";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("비회원은 보낸 순서대로 가격·전성분(표시 순서, 공통·차이)·리뷰 주제별 경향을 보고, 궁합은 LOGIN_REQUIRED")
	void guestSeesComparison() throws Exception {
		long water = ingredient("정제수");
		long niacinamide = ingredient("나이아신아마이드");
		long fragrance = ingredient("향료");
		long a = product("SERUM", 18000, water, niacinamide);
		long b = product("SERUM", 25000, water, fragrance);
		unmatchedLine(b, 3, "알 수 없는 추출물");
		jdbc.update("""
				INSERT INTO product_review_stats (product_id, topic, positive_count, neutral_count, negative_count, updated_at)
				VALUES (?, 'MOISTURE', 7, 2, 1, now()), (?, 'SCENT', 0, 1, 3, now())
				""", a, a);

		compare(null, b, a).andExpect(status().isOk())
			.andExpect(jsonPath("$.products.length()").value(2))
			.andExpect(jsonPath("$.products[0].product.id").value(b))
			.andExpect(jsonPath("$.products[0].product.price").value(25000))
			.andExpect(jsonPath("$.products[1].product.id").value(a))
			.andExpect(jsonPath("$.mixedCategory").value(false))
			.andExpect(jsonPath("$.unavailableProductIds.length()").value(0))
			.andExpect(jsonPath("$.compatStatus").value("LOGIN_REQUIRED"))
			// 전성분: 표시 순서대로, 둘 다 든 성분만 common, 매칭 전 성분은 common 아님
			.andExpect(jsonPath("$.products[0].ingredients.length()").value(3))
			.andExpect(jsonPath("$.products[0].ingredients[0].order").value(1))
			.andExpect(jsonPath("$.products[0].ingredients[0].ingredientId").value(water))
			.andExpect(jsonPath("$.products[0].ingredients[0].common").value(true))
			.andExpect(jsonPath("$.products[0].ingredients[1].ingredientId").value(fragrance))
			.andExpect(jsonPath("$.products[0].ingredients[1].common").value(false))
			.andExpect(jsonPath("$.products[0].ingredients[2].rawName").value("알 수 없는 추출물"))
			.andExpect(jsonPath("$.products[0].ingredients[2].ingredientId").doesNotExist())
			.andExpect(jsonPath("$.products[0].ingredients[2].common").value(false))
			.andExpect(jsonPath("$.products[1].ingredients[1].ingredientId").value(niacinamide))
			.andExpect(jsonPath("$.products[1].ingredients[1].common").value(false))
			.andExpect(jsonPath("$.products[1].ingredients[1].avoided").value(false))
			// 리뷰 경향: 주제 순서대로, 집계 전 상품은 빈 목록
			.andExpect(jsonPath("$.products[0].reviewTopics.length()").value(0))
			.andExpect(jsonPath("$.products[1].reviewTopics[0].topic").value("MOISTURE"))
			.andExpect(jsonPath("$.products[1].reviewTopics[0].label").value("보습"))
			.andExpect(jsonPath("$.products[1].reviewTopics[0].positive").value(7))
			.andExpect(jsonPath("$.products[1].reviewTopics[0].neutral").value(2))
			.andExpect(jsonPath("$.products[1].reviewTopics[0].negative").value(1))
			.andExpect(jsonPath("$.products[1].reviewTopics[1].topic").value("SCENT"))
			.andExpect(jsonPath("$.products[0].compat").doesNotExist());
	}

	@Test
	@DisplayName("상품이 하나면 공통 성분이 없고, 카테고리가 섞이면 mixedCategory")
	void singleAndMixed() throws Exception {
		long water = ingredient("정제수");
		long serum = product("SERUM", 18000, water);
		long cream = product("CREAM", 30000, water);

		compare(null, serum).andExpect(jsonPath("$.products[0].ingredients[0].common").value(false));
		compare(null, serum, cream).andExpect(jsonPath("$.mixedCategory").value(true))
			.andExpect(jsonPath("$.products[0].ingredients[0].common").value(true));
	}

	@Test
	@DisplayName("동의·프로필이 있는 회원은 상품마다 궁합을 보고, 든 기피 성분이 강조된다")
	void memberSeesCompatAndAvoided() throws Exception {
		long water = ingredient("정제수");
		long alcohol = ingredient("알코올");
		long safe = product("TONER", 20000, water);
		long risky = product("TONER", 20000, water, alcohol);
		Cookie member = memberWithProfile();
		mockMvc.perform(withCsrf(put("/api/users/me/ingredient-preferences/" + alcohol), member)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"type\":\"AVOIDED\"}")).andExpect(status().isOk());

		compare(member, safe, risky).andExpect(status().isOk())
			.andExpect(jsonPath("$.compatStatus").value("AVAILABLE"))
			.andExpect(jsonPath("$.products[0].compat.productId").value(safe))
			.andExpect(jsonPath("$.products[0].compat.badge.code").exists())
			.andExpect(jsonPath("$.products[0].ingredients[0].avoided").value(false))
			.andExpect(jsonPath("$.products[1].compat.badge.code").value("AVOID"))
			.andExpect(jsonPath("$.products[1].compat.avoided[0].ingredientId").value(alcohol))
			.andExpect(jsonPath("$.products[1].ingredients[1].ingredientId").value(alcohol))
			.andExpect(jsonPath("$.products[1].ingredients[1].avoided").value(true))
			.andExpect(jsonPath("$.products[1].ingredients[0].avoided").value(false));
	}

	@Test
	@DisplayName("프로필이 없으면 PROFILE_REQUIRED, 동의를 철회하면 CONSENT_REQUIRED로 궁합 없이 나머지를 준다")
	void memberWithoutCompat() throws Exception {
		long product = product("MASK", 5000, ingredient("정제수"));
		Cookie noProfile = member();
		compare(noProfile, product).andExpect(status().isOk())
			.andExpect(jsonPath("$.compatStatus").value("PROFILE_REQUIRED"))
			.andExpect(jsonPath("$.products[0].compat").doesNotExist())
			.andExpect(jsonPath("$.products[0].ingredients.length()").value(1));

		Cookie withdrawn = memberWithProfile();
		mockMvc.perform(withCsrf(delete("/api/users/me/consents/skin-data"), withdrawn)).andExpect(status().isOk());
		compare(withdrawn, product).andExpect(status().isOk())
			.andExpect(jsonPath("$.compatStatus").value("CONSENT_REQUIRED"))
			.andExpect(jsonPath("$.products[0].compat").doesNotExist());
	}

	@Test
	@DisplayName("없거나 숨긴 상품은 빼고 알려주고, 0개·4개 이상·중복·형식 오류는 400")
	void invalidRequests() throws Exception {
		long water = ingredient("정제수");
		long shown = product("SUNCARE", 15000, water);
		long hidden = product("SUNCARE", 15000, water);
		jdbc.update("UPDATE products SET status = 'HIDDEN' WHERE id = ?", hidden);

		compare(null, hidden, shown, Long.MAX_VALUE).andExpect(status().isOk())
			.andExpect(jsonPath("$.products.length()").value(1))
			.andExpect(jsonPath("$.products[0].product.id").value(shown))
			.andExpect(jsonPath("$.unavailableProductIds[0]").value(hidden))
			.andExpect(jsonPath("$.unavailableProductIds[1]").value(Long.MAX_VALUE));
		compare(null, 1, 2, 3, 4).andExpect(status().isBadRequest());
		compare(null, shown, shown).andExpect(status().isBadRequest());
		mockMvc.perform(get(PATH)).andExpect(status().isBadRequest());
		mockMvc.perform(get(PATH).param("productIds", "abc")).andExpect(status().isBadRequest());
	}

	// --- 도움 함수 ---------------------------------------------------------------

	ResultActions compare(Cookie member, long... productIds) throws Exception {
		StringBuilder ids = new StringBuilder();
		for (long id : productIds) {
			ids.append(ids.isEmpty() ? "" : ",").append(id);
		}
		MockHttpServletRequestBuilder request = get(PATH).param("productIds", ids.toString());
		return mockMvc.perform(member == null ? request : request.cookie(member));
	}

	Cookie member() throws Exception {
		String email = "cv-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
		return mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getCookie(AuthCookies.ACCESS_TOKEN);
	}

	Cookie memberWithProfile() throws Exception {
		Cookie member = member();
		mockMvc.perform(withCsrf(put("/api/users/me/skin-profile"), member).contentType(MediaType.APPLICATION_JSON)
			.content("{\"skinType\":\"DRY\",\"sensitive\":false,\"concerns\":[\"DRYNESS\"],"
					+ "\"budgetMin\":10000,\"budgetMax\":30000}"))
			.andExpect(status().isOk());
		return member;
	}

	static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder, Cookie member) {
		return builder.header("X-Requested-With", "fetch").cookie(member);
	}

	long ingredient(String name) {
		return jdbc.queryForObject(
				"INSERT INTO ingredients (standard_name, created_at, updated_at) VALUES (?, now(), now()) RETURNING id",
				Long.class, name + "-" + UUID.randomUUID());
	}

	/** 전성분을 보낸 순서대로 넣은, 성분 정보가 완전한 상품 */
	long product(String category, int price, long... ingredientIds) {
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "출처-" + UUID.randomUUID());
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"브랜드-" + UUID.randomUUID());
		long id = jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories WHERE code = ?), ?, ?, ?, 'COMPLETE', current_date, now(), now())
				RETURNING id
				""", Long.class, brand, category, source, "비교화면-" + UUID.randomUUID(), price);
		int order = 1;
		for (long ingredientId : ingredientIds) {
			jdbc.update("INSERT INTO product_ingredients VALUES (?, ?, ?, (SELECT standard_name FROM ingredients WHERE id = ?))",
					id, order++, ingredientId, ingredientId);
		}
		return id;
	}

	void unmatchedLine(long productId, int order, String rawName) {
		jdbc.update("INSERT INTO product_ingredients (product_id, display_order, raw_name) VALUES (?, ?, ?)", productId,
				order, rawName);
	}
}
