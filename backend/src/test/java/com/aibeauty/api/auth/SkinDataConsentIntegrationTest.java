package com.aibeauty.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.application.SkinDataConsentService;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;

import jakarta.servlet.http.Cookie;

/** 피부 정보 수집·이용 동의 철회·재동의 (FIX-013) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SkinDataConsentIntegrationTest {

	private static final String PATH = "/api/users/me/consents/skin-data";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	SkinDataConsentService skinDataConsentService;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("철회하면 동의 기록에 철회 시각이 남고, 피부 정보와 추천 결과(프로필 사본)는 지워지며, 다른 정보는 남는다")
	void withdrawDeletesSkinData() throws Exception {
		String email = newEmail();
		Cookie access = signup(email);
		long userId = userId(email);
		insertSkinData(userId);
		jdbc.update("INSERT INTO bookmarks (user_id, product_id, created_at) SELECT ?, id, now() FROM products LIMIT 1",
				userId);
		int bookmarks = count("bookmarks", userId);

		mockMvc.perform(request(get(PATH), access))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.agreed").value(true))
			.andExpect(jsonPath("$.agreedAt").isNotEmpty());

		mockMvc.perform(request(delete(PATH), access))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.agreed").value(false))
			.andExpect(jsonPath("$.agreedAt").doesNotExist());

		for (String table : new String[] { "user_skin_profiles", "user_skin_concerns", "user_interest_categories",
				"user_ingredient_preferences", "recommendations" }) {
			assertThat(count(table, userId)).as(table).isZero();
		}
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM recommendations r WHERE r.user_id = ? AND r.profile_snapshot IS NOT NULL
				""", Integer.class, userId)).isZero();
		// 동의 기록은 지우지 않고 철회 시각을 남긴다. 다른 동의와 북마크는 그대로
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM user_consents WHERE user_id = ? AND consent_type = 'SKIN_DATA' AND withdrawn_at IS NOT NULL
				""", Integer.class, userId)).isOne();
		assertThat(jdbc.queryForObject("""
				SELECT count(*) FROM user_consents WHERE user_id = ? AND consent_type <> 'SKIN_DATA' AND withdrawn_at IS NULL
				""", Integer.class, userId)).isEqualTo(3);
		assertThat(count("bookmarks", userId)).isEqualTo(bookmarks);

		// 이미 철회한 상태에서 다시 철회해도 같은 결과
		mockMvc.perform(request(delete(PATH), access)).andExpect(status().isOk())
			.andExpect(jsonPath("$.agreed").value(false));
	}

	@Test
	@DisplayName("철회 상태에서는 피부 정보가 필요한 기능이 SKIN_DATA_CONSENT_REQUIRED로 막히고, 다시 동의하면 쓸 수 있다")
	void requireConsentAndAgreeAgain() throws Exception {
		String email = newEmail();
		Cookie access = signup(email);
		long userId = userId(email);
		assertThatCode(() -> skinDataConsentService.requireConsent(userId)).doesNotThrowAnyException();

		mockMvc.perform(request(delete(PATH), access)).andExpect(status().isOk());
		assertThatThrownBy(() -> skinDataConsentService.requireConsent(userId)).isInstanceOf(BusinessException.class)
			.satisfies(e -> assertThat(((BusinessException) e).errorCode().name())
				.isEqualTo("SKIN_DATA_CONSENT_REQUIRED"));

		mockMvc.perform(request(put(PATH), access))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.agreed").value(true));
		assertThatCode(() -> skinDataConsentService.requireConsent(userId)).doesNotThrowAnyException();
		// 철회한 기록은 남고, 새 동의 기록이 현재 약관 버전으로 추가된다
		assertThat(jdbc.queryForList("""
				SELECT terms_version FROM user_consents WHERE user_id = ? AND consent_type = 'SKIN_DATA' AND withdrawn_at IS NULL
				""", String.class, userId)).containsExactly("2026-11");
		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM user_consents WHERE user_id = ? AND consent_type = 'SKIN_DATA'", Integer.class,
				userId)).isEqualTo(2);

		// 이미 동의한 상태에서 다시 동의해도 기록이 늘지 않는다
		mockMvc.perform(request(put(PATH), access)).andExpect(status().isOk());
		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM user_consents WHERE user_id = ? AND consent_type = 'SKIN_DATA'", Integer.class,
				userId)).isEqualTo(2);
	}

	@Test
	@DisplayName("로그인하지 않았거나 CSRF 헤더 없이 변경하면 거절")
	void requiresLoginAndCsrfHeader() throws Exception {
		mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
		Cookie access = signup(newEmail());
		mockMvc.perform(delete(PATH).cookie(access)).andExpect(status().isForbidden());
		mockMvc.perform(put(PATH).cookie(access)).andExpect(status().isForbidden());
	}

	private void insertSkinData(long userId) {
		jdbc.update("""
				INSERT INTO user_skin_profiles (user_id, skin_type, is_sensitive, budget_min, budget_max, created_at, updated_at)
				VALUES (?, 'OILY', true, 10000, 30000, now(), now())
				""", userId);
		jdbc.update("INSERT INTO user_skin_concerns (user_id, concern_id) SELECT ?, id FROM skin_concerns LIMIT 2", userId);
		jdbc.update("INSERT INTO user_interest_categories (user_id, category_id) SELECT ?, id FROM categories LIMIT 1",
				userId);
		String ingredient = "동의철회테스트성분-" + UUID.randomUUID();
		jdbc.update("INSERT INTO ingredients (standard_name, created_at, updated_at) VALUES (?, now(), now())", ingredient);
		jdbc.update("""
				INSERT INTO user_ingredient_preferences (user_id, ingredient_id, preference_type, created_at)
				SELECT ?, id, 'AVOIDED', now() FROM ingredients WHERE standard_name = ?
				""", userId, ingredient);
		String version = "t-" + UUID.randomUUID().toString().substring(0, 8);
		jdbc.update("""
				INSERT INTO rule_versions (version, weights, thresholds, created_at) VALUES (?, '{}', '{}', now())
				""", version);
		jdbc.update("""
				INSERT INTO recommendations (user_id, rule_version_id, profile_snapshot, created_at)
				SELECT ?, id, '{"skinType":"OILY"}', now() FROM rule_versions WHERE version = ?
				""", userId, version);
		for (String table : new String[] { "user_skin_profiles", "user_skin_concerns", "user_interest_categories",
				"user_ingredient_preferences", "recommendations" }) {
			assertThat(count(table, userId)).as(table).isPositive();
		}
	}

	private int count(String table, long userId) {
		return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE user_id = ?", Integer.class, userId);
	}

	private long userId(String email) {
		return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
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

	private static MockHttpServletRequestBuilder request(MockHttpServletRequestBuilder builder, Cookie access) {
		return builder.header("X-Requested-With", "fetch").cookie(access);
	}

	private static String newEmail() {
		return "skin-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
	}
}
