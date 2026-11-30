package com.aibeauty.api.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.hamcrest.Matchers;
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

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.VerifiedEmails;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;
import com.aibeauty.api.profile.application.IngredientPreferenceService;
import com.aibeauty.api.profile.domain.PreferenceType;

import jakarta.servlet.http.Cookie;

/** 선호·기피 성분 설정 (FR-PRF-02, 03) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IngredientPreferenceIntegrationTest {

	private static final String PATH = "/api/users/me/ingredient-preferences";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	IngredientPreferenceService service;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("등록하면 표준명과 함께 등록 순서대로 보이고, 빼면 목록에서 사라진다")
	void registerListRemove() throws Exception {
		Cookie access = signup(newEmail());
		long a = ingredient();
		long b = ingredient();
		long c = ingredient();

		register(access, a, "AVOIDED").andExpect(status().isOk());
		register(access, b, "AVOIDED").andExpect(status().isOk());
		register(access, c, "PREFERRED").andExpect(status().isOk())
			.andExpect(jsonPath("$.avoided.limit").value(20))
			.andExpect(jsonPath("$.preferred.limit").value(10))
			.andExpect(jsonPath("$.avoided.items[*].ingredientId").value(Matchers.contains((int) a, (int) b)))
			.andExpect(jsonPath("$.avoided.items[0].standardName").value(name(a)))
			.andExpect(jsonPath("$.preferred.items[*].ingredientId").value(Matchers.contains((int) c)));

		mockMvc.perform(withCsrf(delete(PATH + "/" + a), access))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.avoided.items[*].ingredientId").value(Matchers.contains((int) b)));
		// 없는 성분을 빼도 같은 결과
		mockMvc.perform(withCsrf(delete(PATH + "/" + a), access)).andExpect(status().isOk());
		mockMvc.perform(get(PATH).cookie(access))
			.andExpect(jsonPath("$.avoided.items", Matchers.hasSize(1)))
			.andExpect(jsonPath("$.preferred.items", Matchers.hasSize(1)));
	}

	@Test
	@DisplayName("기피 21번째, 선호 11번째는 PREFERENCE_LIMIT_EXCEEDED로 거절")
	void limits() throws Exception {
		Cookie access = signup(newEmail());
		for (int i = 0; i < 20; i++) register(access, ingredient(), "AVOIDED").andExpect(status().isOk());
		register(access, ingredient(), "AVOIDED").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("PREFERENCE_LIMIT_EXCEEDED"))
			.andExpect(jsonPath("$.message").value("기피 성분은 최대 20개까지 등록할 수 있어요. 다른 성분을 빼고 다시 등록해 주세요."));

		for (int i = 0; i < 10; i++) register(access, ingredient(), "PREFERRED").andExpect(status().isOk());
		register(access, ingredient(), "PREFERRED").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("선호 성분은 최대 10개까지 등록할 수 있어요. 다른 성분을 빼고 다시 등록해 주세요."));
	}

	@Test
	@DisplayName("반대쪽 목록에 있는 성분은 옮기지 않고 409, 같은 목록에 다시 등록하면 그대로")
	void conflictAndIdempotent() throws Exception {
		Cookie access = signup(newEmail());
		long a = ingredient();
		register(access, a, "AVOIDED").andExpect(status().isOk());

		register(access, a, "PREFERRED").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("PREFERENCE_CONFLICT"))
			.andExpect(jsonPath("$.message").value("이미 기피 성분에 등록된 성분이에요. 기피 성분에서 먼저 빼 주세요."));
		register(access, a, "AVOIDED").andExpect(status().isOk())
			.andExpect(jsonPath("$.avoided.items", Matchers.hasSize(1)))
			.andExpect(jsonPath("$.preferred.items", Matchers.hasSize(0)));
	}

	@Test
	@DisplayName("별칭으로 찾은 성분(자동완성 id)은 표준 성분으로 등록된다")
	void aliasRegistersStandardIngredient() throws Exception {
		Cookie access = signup(newEmail());
		long standard = ingredient();
		String alias = "별칭" + UUID.randomUUID().toString().substring(0, 8);
		jdbc.update("INSERT INTO ingredient_aliases (ingredient_id, alias, normalized_alias) VALUES (?, ?, ?)",
				standard, alias, alias.toLowerCase());

		String body = mockMvc.perform(get("/api/search/autocomplete").param("q", alias))
			.andExpect(jsonPath("$.ingredients[0].matchedAlias").value(alias))
			.andReturn().getResponse().getContentAsString();
		long found = ((Number) com.jayway.jsonpath.JsonPath.read(body, "$.ingredients[0].id")).longValue();

		register(access, found, "AVOIDED").andExpect(status().isOk())
			.andExpect(jsonPath("$.avoided.items[0].ingredientId").value((int) standard))
			.andExpect(jsonPath("$.avoided.items[0].standardName").value(name(standard)));
	}

	@Test
	@DisplayName("없는 성분 404, 잘못된 구분값 400")
	void invalidInput() throws Exception {
		Cookie access = signup(newEmail());
		register(access, Long.MAX_VALUE, "AVOIDED").andExpect(status().isNotFound());
		register(access, ingredient(), "LOVED").andExpect(status().isBadRequest());
		mockMvc.perform(withCsrf(put(PATH + "/" + ingredient()), access).contentType(MediaType.APPLICATION_JSON)
			.content("{}")).andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("피부 정보 동의를 철회했으면 SKIN_DATA_CONSENT_REQUIRED, 다시 동의하면 등록된다")
	void requiresSkinDataConsent() throws Exception {
		Cookie access = signup(newEmail());
		long a = ingredient();
		register(access, a, "AVOIDED").andExpect(status().isOk());

		mockMvc.perform(withCsrf(delete("/api/users/me/consents/skin-data"), access)).andExpect(status().isOk());
		// 철회하면 등록했던 성분도 지워진다 (FIX-013)
		mockMvc.perform(get(PATH).cookie(access)).andExpect(jsonPath("$.avoided.items", Matchers.hasSize(0)));
		register(access, a, "AVOIDED").andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("SKIN_DATA_CONSENT_REQUIRED"));

		mockMvc.perform(withCsrf(put("/api/users/me/consents/skin-data"), access)).andExpect(status().isOk());
		register(access, a, "AVOIDED").andExpect(status().isOk());
	}

	@Test
	@DisplayName("로그인하지 않았거나 CSRF 헤더 없이 변경하면 거절")
	void requiresLoginAndCsrfHeader() throws Exception {
		mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
		Cookie access = signup(newEmail());
		mockMvc.perform(put(PATH + "/" + ingredient()).cookie(access).contentType(MediaType.APPLICATION_JSON)
			.content("{\"type\":\"AVOIDED\"}")).andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("동시에 25개를 등록해도 기피 성분은 정확히 20개만 들어간다")
	void concurrentRegistrationRespectsLimit() throws Exception {
		String email = newEmail();
		signup(email);
		long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
		List<Long> ingredients = new ArrayList<>();
		for (int i = 0; i < 25; i++) ingredients.add(ingredient());

		ExecutorService pool = Executors.newFixedThreadPool(10);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Boolean>> results = new ArrayList<>();
		try {
			for (long ingredientId : ingredients) {
				results.add(pool.submit(() -> {
					start.await();
					try {
						service.register(userId, ingredientId, PreferenceType.AVOIDED);
						return true;
					}
					catch (BusinessException e) {
						return false;
					}
				}));
			}
			start.countDown();
			long passed = 0;
			for (Future<Boolean> result : results) {
				if (result.get()) passed++;
			}
			assertThat(passed).isEqualTo(20);
		}
		finally {
			pool.shutdownNow();
		}
		assertThat(jdbc.queryForObject("SELECT count(*) FROM user_ingredient_preferences WHERE user_id = ?",
				Integer.class, userId)).isEqualTo(20);
	}

	@Test
	@DisplayName("기피 성분으로 등록하면 검색의 '기피 성분 제외'에서 그 성분이 든 상품이 빠진다")
	void avoidedIngredientExcludedFromSearch() throws Exception {
		Cookie access = signup(newEmail());
		String tag = UUID.randomUUID().toString().substring(0, 8);
		long avoided = ingredient();
		long safe = ingredient();
		long source = jdbc.queryForObject(
				"INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id", Long.class,
				"출처-" + tag);
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"브랜드-" + tag);
		product(brand, source, "기피상품" + tag, avoided);
		product(brand, source, "안전상품" + tag, safe);

		register(access, avoided, "AVOIDED").andExpect(status().isOk());

		mockMvc.perform(get("/api/search").param("q", tag).cookie(access))
			.andExpect(jsonPath("$.products.items", Matchers.hasSize(2)));
		mockMvc.perform(get("/api/search").param("q", tag).param("excludeAvoided", "true").cookie(access))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.products.items[*].name").value(Matchers.contains("안전상품" + tag)));
	}

	private void product(long brandId, long sourceId, String name, long ingredientId) {
		long productId = jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories WHERE code = 'TONER'), ?, ?, 10000, 'COMPLETE', current_date, now(), now())
				RETURNING id
				""", Long.class, brandId, sourceId, name);
		jdbc.update("INSERT INTO product_ingredients VALUES (?, 1, ?, (SELECT standard_name FROM ingredients WHERE id = ?))",
				productId, ingredientId, ingredientId);
	}

	private long ingredient() {
		return jdbc.queryForObject(
				"INSERT INTO ingredients (standard_name, created_at, updated_at) VALUES (?, now(), now()) RETURNING id",
				Long.class, "선호기피테스트-" + UUID.randomUUID());
	}

	private String name(long ingredientId) {
		return jdbc.queryForObject("SELECT standard_name FROM ingredients WHERE id = ?", String.class, ingredientId);
	}

	private ResultActions register(Cookie access, long ingredientId, String type) throws Exception {
		return mockMvc.perform(withCsrf(put(PATH + "/" + ingredientId), access).contentType(MediaType.APPLICATION_JSON)
			.content("{\"type\":\"" + type + "\"}"));
	}

	private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder withCsrf(
			org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder, Cookie access) {
		return builder.header("X-Requested-With", "fetch").cookie(access);
	}

	private Cookie signup(String email) throws Exception {
		return mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getCookie(AuthCookies.ACCESS_TOKEN);
	}

	private static String newEmail() {
		return "pref-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
	}
}
