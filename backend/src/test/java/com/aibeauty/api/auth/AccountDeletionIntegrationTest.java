package com.aibeauty.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.application.LoginEmailKey;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;

import jakarta.servlet.http.Cookie;

/** 회원 탈퇴 (FR-AUTH-04, NFR-PRIV-04, FIX-012) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountDeletionIntegrationTest {

	private static final String PASSWORD = "password123";

	/** users를 참조하는 FK 목록 (테이블, 컬럼, 삭제 규칙) */
	private static final String USER_FOREIGN_KEYS = """
			SELECT tc.table_name, kcu.column_name, rc.delete_rule
			FROM information_schema.table_constraints tc
			JOIN information_schema.key_column_usage kcu
			  ON kcu.constraint_name = tc.constraint_name AND kcu.table_schema = tc.table_schema
			JOIN information_schema.referential_constraints rc
			  ON rc.constraint_name = tc.constraint_name AND rc.constraint_schema = tc.table_schema
			JOIN information_schema.constraint_column_usage ccu
			  ON ccu.constraint_name = tc.constraint_name AND ccu.table_schema = tc.table_schema
			WHERE tc.constraint_type = 'FOREIGN KEY' AND ccu.table_name = 'users' AND tc.table_schema = current_schema()
			""";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	LoginEmailKey loginEmailKey;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("탈퇴하면 회원 행과 딸린 개인정보가 모두 지워지고, 쿠키도 지워지며, 기존 쿠키로는 접근할 수 없다")
	void deletesEverything() throws Exception {
		String email = newEmail();
		MockHttpServletResponse signup = signup(email);
		Cookie access = signup.getCookie(AuthCookies.ACCESS_TOKEN);
		Cookie refresh = signup.getCookie(AuthCookies.REFRESH_TOKEN);
		long userId = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
		UUID actorKey = jdbc.queryForObject("SELECT actor_key FROM users WHERE id = ?", UUID.class, userId);
		jdbc.update("""
				INSERT INTO user_skin_profiles (user_id, skin_type, is_sensitive, created_at, updated_at)
				VALUES (?, 'DRY', true, now(), now())
				""", userId);
		// 로그인 실패 기록 (이메일 HMAC 값으로 남음)
		mockMvc.perform(json(post("/api/auth/login"), "{\"email\":\"" + email + "\",\"password\":\"wrong12345\"}"))
			.andExpect(status().isUnauthorized());

		MockHttpServletResponse withdrawal = withdraw(access, PASSWORD).andExpect(status().isNoContent())
			.andReturn().getResponse();

		// 로그인 쿠키를 지운다
		assertThat(withdrawal.getHeaders(HttpHeaders.SET_COOKIE))
			.anyMatch(h -> h.startsWith(AuthCookies.ACCESS_TOKEN + "=;") && h.contains("Max-Age=0"))
			.anyMatch(h -> h.startsWith(AuthCookies.REFRESH_TOKEN + "=;") && h.contains("Max-Age=0"));

		// users와 users를 참조하는 모든 테이블에서 이 회원의 행이 사라졌다 (NFR-PRIV-04 검증 방법)
		assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE id = ?", Integer.class, userId)).isZero();
		for (Map<String, Object> fk : jdbc.queryForList(USER_FOREIGN_KEYS)) {
			String sql = "SELECT count(*) FROM " + fk.get("table_name") + " WHERE " + fk.get("column_name") + " = ?";
			assertThat(jdbc.queryForObject(sql, Integer.class, userId)).as(sql).isZero();
		}
		// 이메일 원문이 남는 인증 기록, 이메일 HMAC 값으로 남는 로그인 실패 기록도 지웠다
		assertThat(jdbc.queryForObject("SELECT count(*) FROM email_verifications WHERE email = ?", Integer.class, email))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM login_attempts WHERE email_key = ?", Integer.class,
				loginEmailKey.of(email))).isZero();
		// 어디에도 actor_key와 계정을 잇는 정보가 남지 않는다 (행동 기록은 actor_key로만 남아 누구의 것인지 알 수 없음)
		assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE actor_key = ?", Integer.class, actorKey)).isZero();

		// 기존 쿠키: 내 정보 조회와 토큰 재발급 모두 거절
		mockMvc.perform(get("/api/users/me").cookie(access)).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/auth/refresh").header("X-Requested-With", "fetch").cookie(refresh))
			.andExpect(status().isUnauthorized());
		// 같은 계정으로 다시 탈퇴할 수도 없다
		withdraw(access, PASSWORD).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("탈퇴 후 같은 이메일로 다시 가입할 수 있다")
	void canSignUpAgain() throws Exception {
		String email = newEmail();
		Cookie access = signup(email).getCookie(AuthCookies.ACCESS_TOKEN);
		withdraw(access, PASSWORD).andExpect(status().isNoContent());

		assertThat(signup(email).getStatus()).isEqualTo(201);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class, email)).isOne();
	}

	@Test
	@DisplayName("비밀번호가 틀리면 PASSWORD_MISMATCH(비밀번호 입력란)로 거절하고 아무것도 지우지 않는다")
	void wrongPassword() throws Exception {
		String email = newEmail();
		Cookie access = signup(email).getCookie(AuthCookies.ACCESS_TOKEN);

		withdraw(access, "wrong12345").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("PASSWORD_MISMATCH"))
			.andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
		withdraw(access, "").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("password"));

		assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class, email)).isOne();
		mockMvc.perform(get("/api/users/me").cookie(access)).andExpect(status().isOk());
	}

	@Test
	@DisplayName("로그인하지 않았거나 CSRF 헤더가 없으면 거절")
	void requiresLoginAndCsrfHeader() throws Exception {
		mockMvc.perform(json(post("/api/users/me/withdrawal"), "{\"password\":\"" + PASSWORD + "\"}"))
			.andExpect(status().isUnauthorized());

		Cookie access = signup(newEmail()).getCookie(AuthCookies.ACCESS_TOKEN);
		mockMvc.perform(post("/api/users/me/withdrawal").contentType(MediaType.APPLICATION_JSON).cookie(access)
			.content("{\"password\":\"" + PASSWORD + "\"}"))
			.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("users를 참조하는 FK는 모두 CASCADE(개인정보) 또는 SET NULL(운영자 기록)이라 탈퇴가 막히지 않는다")
	void allUserForeignKeysAllowDeletion() {
		List<Map<String, Object>> fks = jdbc.queryForList(USER_FOREIGN_KEYS);
		assertThat(fks).isNotEmpty();
		for (Map<String, Object> fk : fks) {
			assertThat(fk.get("delete_rule")).as(fk.get("table_name") + "." + fk.get("column_name"))
				.isIn("CASCADE", "SET NULL");
		}
	}

	private MockHttpServletResponse signup(String email) throws Exception {
		return mockMvc
			.perform(json(post("/api/auth/signup"), VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email),
					PASSWORD)))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse();
	}

	private ResultActions withdraw(Cookie access, String password) throws Exception {
		return mockMvc.perform(json(post("/api/users/me/withdrawal"), "{\"password\":\"" + password + "\"}")
			.cookie(access));
	}

	private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, String body) {
		return builder.contentType(MediaType.APPLICATION_JSON).header("X-Requested-With", "fetch").content(body);
	}

	private static String newEmail() {
		return "bye-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
	}
}
