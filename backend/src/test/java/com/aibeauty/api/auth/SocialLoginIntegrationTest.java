package com.aibeauty.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.oauth.GoogleOAuthClient;
import com.aibeauty.api.auth.oauth.GoogleOAuthClient.GoogleIdentity;
import com.aibeauty.api.auth.oauth.GoogleOAuthClient.GoogleOAuthException;
import com.aibeauty.api.auth.oauth.OAuthCookies;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;

import jakarta.servlet.http.Cookie;

/**
 * 구글 로그인·가입 (FIX-010, FR-AUTH-06). 구글 호출은 가짜(GoogleOAuthClient 목)로 바꾸고,
 * 시작 → 콜백 → (동의) 가입 흐름과 연결 정책을 API로 확인한다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
		"app.auth.oauth.frontend-base-url=http://front.test",
		"app.auth.oauth.google.client-id=test-client-id",
		"app.auth.oauth.google.client-secret=test-client-secret" })
class SocialLoginIntegrationTest {

	private static final String FRONT = "http://front.test";
	private static final String PASSWORD = "password123";
	private static final String ALL_AGREED = """
			{"nickname":"구글유저","agreements":{"ageOver14":true,"terms":true,"privacy":true,"skinData":true}}
			""";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	GoogleOAuthClient google;

	@MockitoBean
	AuthMailSender mailSender;

	@BeforeEach
	void setUp() {
		when(google.authorizationUri(anyString(), anyString(), anyString(), anyBoolean()))
			.thenReturn(URI.create("https://accounts.google.test/auth"));
	}

	@Test
	@DisplayName("시작: 구글로 보내고, state·PKCE를 담은 HttpOnly 쿠키를 소셜 로그인 경로로만 준다")
	void startRedirectsToGoogle() throws Exception {
		MockHttpServletResponse response = mockMvc.perform(get("/api/auth/oauth/google/start"))
			.andExpect(status().isFound())
			.andExpect(header().string(HttpHeaders.LOCATION, "https://accounts.google.test/auth"))
			.andReturn()
			.getResponse();

		assertThat(response.getHeaders(HttpHeaders.SET_COOKIE)).anyMatch(h -> h.startsWith(OAuthCookies.STATE + "=")
				&& h.contains("Path=/api/auth/oauth") && h.contains("HttpOnly") && h.contains("SameSite=Lax"));
		// 구글에는 verifier가 아니라 challenge만 보낸다
		String[] parts = response.getCookie(OAuthCookies.STATE).getValue().split("\\.");
		verify(google).authorizationUri(eq(parts[1]), any(), eq(parts[3]), eq(false));
		verify(google, never()).authorizationUri(any(), eq(parts[2]), any(), anyBoolean());
	}

	@Test
	@DisplayName("처음 시작: 동의 화면으로 보내고, 동의 후 비밀번호 없는 회원으로 가입·로그인한다. 다음부터는 바로 로그인")
	void firstLoginSignsUpAfterConsent() throws Exception {
		String email = newEmail();
		String sub = newSub();
		Cookie state = start("/api/auth/oauth/google/start");
		givenGoogle(state, "code-1", new GoogleIdentity(sub, email.toUpperCase(), true));

		MockHttpServletResponse callback = callback(state, "code-1")
			.andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/signup/social"))
			.andReturn()
			.getResponse();
		// 동의 전에는 회원을 만들지 않고 로그인 쿠키도 주지 않는다
		assertThat(countUsers(email)).isZero();
		assertThat(callback.getCookie(AuthCookies.ACCESS_TOKEN)).isNull();
		Cookie ticket = callback.getCookie(OAuthCookies.SIGNUP_TICKET);
		assertThat(callback.getHeaders(HttpHeaders.SET_COOKIE))
			.anyMatch(h -> h.startsWith(OAuthCookies.SIGNUP_TICKET + "=") && h.contains("HttpOnly"))
			// state 쿠키는 한 번 쓰고 지운다
			.anyMatch(h -> h.startsWith(OAuthCookies.STATE + "=;") && h.contains("Max-Age=0"));

		// 동의 화면: 가입될 이메일 (소문자로 정규화)
		mockMvc.perform(get("/api/auth/oauth/google/signup").cookie(ticket))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value(email));

		// 필수 동의(피부 정보 별도 동의 포함)를 하나라도 빠뜨리면 가입하지 않는다
		signup(ticket, ALL_AGREED.replace("\"skinData\":true", "\"skinData\":false"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("REQUIRED_CONSENT_MISSING"));

		MockHttpServletResponse signup = signup(ticket, ALL_AGREED).andExpect(status().isCreated())
			.andExpect(jsonPath("$.email").value(email))
			.andExpect(jsonPath("$.nickname").value("구글유저"))
			.andExpect(jsonPath("$.hasPassword").value(false))
			.andReturn()
			.getResponse();
		assertThat(signup.getCookie(AuthCookies.ACCESS_TOKEN).getValue()).isNotBlank();
		assertThat(signup.getHeaders(HttpHeaders.SET_COOKIE))
			.anyMatch(h -> h.startsWith(OAuthCookies.SIGNUP_TICKET + "=;") && h.contains("Max-Age=0"));

		long userId = userId(email);
		assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, userId)).isNull();
		assertThat(jdbc.queryForList("SELECT consent_type FROM user_consents WHERE user_id = ?", String.class, userId))
			.containsExactlyInAnyOrder("AGE_OVER_14", "TERMS", "PRIVACY", "SKIN_DATA");
		assertThat(jdbc.queryForObject(
				"SELECT user_id FROM user_social_accounts WHERE provider = 'GOOGLE' AND provider_user_id = ?",
				Long.class, sub)).isEqualTo(userId);

		// 티켓은 한 번만 쓸 수 있다
		signup(ticket, ALL_AGREED).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_SOCIAL_SIGNUP_TICKET"));

		// 다음 로그인: 동의 화면 없이 바로 로그인
		Cookie again = start("/api/auth/oauth/google/start");
		givenGoogle(again, "code-2", new GoogleIdentity(sub, email, true));
		MockHttpServletResponse login = callback(again, "code-2")
			.andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/"))
			.andReturn()
			.getResponse();
		mockMvc.perform(get("/api/users/me").cookie(login.getCookie(AuthCookies.ACCESS_TOKEN)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(userId));
		assertThat(countUsers(email)).isOne();
	}

	@Test
	@DisplayName("이메일로 가입·인증한 회원과 같은 이메일의 구글 계정(이메일 인증됨)은 같은 회원으로 연결해 로그인한다")
	void linksExistingEmailAccount() throws Exception {
		String email = newEmail();
		String sub = newSub();
		emailSignup(email);
		long userId = userId(email);

		Cookie state = mockMvc.perform(get("/api/auth/oauth/google/start").param("next", "/products/1?tab=review"))
			.andReturn()
			.getResponse()
			.getCookie(OAuthCookies.STATE);
		givenGoogle(state, "code-link", new GoogleIdentity(sub, email, true));
		MockHttpServletResponse login = callback(state, "code-link")
			// 로그인 전에 보던 화면으로 돌아간다
			.andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/products/1?tab=review"))
			.andReturn()
			.getResponse();

		mockMvc.perform(get("/api/users/me").cookie(login.getCookie(AuthCookies.ACCESS_TOKEN)))
			.andExpect(jsonPath("$.id").value(userId))
			.andExpect(jsonPath("$.hasPassword").value(true));
		assertThat(countUsers(email)).isOne();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM user_social_accounts WHERE user_id = ?", Integer.class,
				userId)).isOne();
		// 비밀번호 로그인도 그대로 된다
		mockMvc.perform(json(post("/api/auth/login"), "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
			.andExpect(status().isOk());
	}

	@Test
	@DisplayName("구글이 이메일을 인증하지 않은 계정은 같은 이메일의 회원에 연결하지도, 새로 가입시키지도 않는다")
	void unverifiedGoogleEmailIsRejected() throws Exception {
		String email = newEmail();
		emailSignup(email);

		Cookie state = start("/api/auth/oauth/google/start");
		givenGoogle(state, "code-unverified", new GoogleIdentity(newSub(), email, false));
		MockHttpServletResponse response = callback(state, "code-unverified")
			.andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/login?error=EMAIL_NOT_VERIFIED"))
			.andReturn()
			.getResponse();

		assertThat(response.getCookie(AuthCookies.ACCESS_TOKEN)).isNull();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM user_social_accounts WHERE user_id = ?", Integer.class,
				userId(email))).isZero();

		String newEmail = newEmail();
		Cookie state2 = start("/api/auth/oauth/google/start");
		givenGoogle(state2, "code-unverified-2", new GoogleIdentity(newSub(), newEmail, false));
		callback(state2, "code-unverified-2")
			.andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/login?error=EMAIL_NOT_VERIFIED"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM oauth_signup_tickets WHERE email = ?", Integer.class,
				newEmail)).isZero();
	}

	@Test
	@DisplayName("같은 이메일의 회원에 이미 다른 구글 계정이 연결돼 있으면 ACCOUNT_CONFLICT")
	void anotherGoogleAccountAlreadyLinked() throws Exception {
		String email = newEmail();
		emailSignup(email);
		Cookie first = start("/api/auth/oauth/google/start");
		givenGoogle(first, "code-a", new GoogleIdentity(newSub(), email, true));
		callback(first, "code-a").andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/"));

		Cookie second = start("/api/auth/oauth/google/start");
		givenGoogle(second, "code-b", new GoogleIdentity(newSub(), email, true));
		callback(second, "code-b")
			.andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/login?error=ACCOUNT_CONFLICT"));
	}

	@Test
	@DisplayName("state가 없거나 다르면 구글을 호출하지 않고 INVALID_STATE, 취소는 CANCELLED, 구글 오류는 PROVIDER_ERROR")
	void callbackFailures() throws Exception {
		mockMvc.perform(get("/api/auth/oauth/google/callback").param("state", "x").param("code", "c"))
			.andExpect(status().isFound())
			.andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/login?error=INVALID_STATE"));

		Cookie state = start("/api/auth/oauth/google/start");
		mockMvc.perform(get("/api/auth/oauth/google/callback").cookie(state).param("state", "other").param("code", "c"))
			.andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/login?error=INVALID_STATE"));
		verify(google, never()).exchange(any(), any(), any());

		mockMvc.perform(get("/api/auth/oauth/google/callback").cookie(state)
			.param("state", stateOf(state))
			.param("error", "access_denied"))
			.andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/login?error=CANCELLED"));

		when(google.exchange(eq("bad-code"), any(), any())).thenThrow(new GoogleOAuthException("invalid_grant"));
		callback(state, "bad-code")
			.andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/login?error=PROVIDER_ERROR"));
	}

	@Test
	@DisplayName("다른 사이트로 가는 next는 무시하고 홈으로 보낸다")
	void unsafeNextFallsBackToHome() throws Exception {
		String email = newEmail();
		String sub = newSub();
		emailSignup(email);
		for (String next : new String[] { "//evil.test", "https://evil.test", "/\\evil.test" }) {
			Cookie state = mockMvc.perform(get("/api/auth/oauth/google/start").param("next", next))
				.andReturn()
				.getResponse()
				.getCookie(OAuthCookies.STATE);
			givenGoogle(state, "code-next", new GoogleIdentity(sub, email, true));
			callback(state, "code-next").andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/"));
		}
	}

	@Test
	@DisplayName("비밀번호 없는 소셜 계정에 비밀번호로 로그인하면 없는 이메일과 같은 INVALID_CREDENTIALS")
	void passwordLoginOnSocialOnlyAccount() throws Exception {
		String email = newEmail();
		socialSignup(email, newSub());

		mockMvc.perform(json(post("/api/auth/login"), "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	@DisplayName("소셜 전용 계정의 탈퇴: 구글 재인증 없이는 거절, 재인증 후 같은 회원만 탈퇴할 수 있다")
	void socialOnlyWithdrawalRequiresReauth() throws Exception {
		String email = newEmail();
		String sub = newSub();
		Cookie access = socialSignup(email, sub).getCookie(AuthCookies.ACCESS_TOKEN);

		withdraw(access, null, "{}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("SOCIAL_REAUTH_REQUIRED"));

		// 연결되지 않은 구글 계정으로 재인증하면 탈퇴 화면으로 오류와 함께 돌아간다
		Cookie wrong = start("/api/auth/oauth/google/reauth");
		verify(google).authorizationUri(eq(stateOf(wrong)), any(), any(), eq(true));
		givenGoogle(wrong, "code-wrong", new GoogleIdentity(newSub(), newEmail(), true));
		callback(wrong, "code-wrong")
			.andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/my/withdraw?error=NOT_LINKED"));

		Cookie state = start("/api/auth/oauth/google/reauth");
		givenGoogle(state, "code-reauth", new GoogleIdentity(sub, email, true));
		MockHttpServletResponse reauth = callback(state, "code-reauth")
			.andExpect(header().string(HttpHeaders.LOCATION, FRONT + "/my/withdraw?reauth=ok"))
			.andReturn()
			.getResponse();
		assertThat(reauth.getHeaders(HttpHeaders.SET_COOKIE)).anyMatch(
				h -> h.startsWith(OAuthCookies.WITHDRAWAL_REAUTH + "=") && h.contains("Path=/api/users/me/withdrawal"));
		Cookie proof = reauth.getCookie(OAuthCookies.WITHDRAWAL_REAUTH);

		// 다른 회원의 재인증 값으로는 탈퇴할 수 없다
		Cookie otherAccess = socialSignup(newEmail(), newSub()).getCookie(AuthCookies.ACCESS_TOKEN);
		withdraw(otherAccess, proof, "{}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("SOCIAL_REAUTH_REQUIRED"));

		withdraw(access, proof, "{}").andExpect(status().isNoContent());
		assertThat(countUsers(email)).isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM user_social_accounts WHERE provider_user_id = ?",
				Integer.class, sub)).isZero();
	}

	@Test
	@DisplayName("비밀번호가 있는 계정은 구글을 연결해도 탈퇴할 때 비밀번호를 받는다")
	void linkedAccountWithdrawalStillNeedsPassword() throws Exception {
		String email = newEmail();
		Cookie access = emailSignup(email).getCookie(AuthCookies.ACCESS_TOKEN);

		withdraw(access, null, "{}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("PASSWORD_REQUIRED"))
			.andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
		withdraw(access, null, "{\"password\":\"" + PASSWORD + "\"}").andExpect(status().isNoContent());
	}

	// --- helpers ---

	private Cookie start(String path) throws Exception {
		return mockMvc.perform(get(path)).andExpect(status().isFound()).andReturn().getResponse()
			.getCookie(OAuthCookies.STATE);
	}

	/** 이 state 쿠키의 verifier·nonce로 code를 교환하면 identity를 돌려주게 한다 */
	private void givenGoogle(Cookie state, String code, GoogleIdentity identity) {
		String[] parts = state.getValue().split("\\.");
		when(google.exchange(code, parts[2], parts[3])).thenReturn(identity);
	}

	private ResultActions callback(Cookie state, String code) throws Exception {
		return mockMvc
			.perform(get("/api/auth/oauth/google/callback").cookie(state).param("state", stateOf(state))
				.param("code", code))
			.andExpect(status().isFound());
	}

	private static String stateOf(Cookie state) {
		return state.getValue().split("\\.")[1];
	}

	private ResultActions signup(Cookie ticket, String body) throws Exception {
		return mockMvc.perform(json(post("/api/auth/oauth/google/signup"), body).cookie(ticket));
	}

	private MockHttpServletResponse socialSignup(String email, String sub) throws Exception {
		Cookie state = start("/api/auth/oauth/google/start");
		String code = "code-" + sub;
		givenGoogle(state, code, new GoogleIdentity(sub, email, true));
		Cookie ticket = callback(state, code).andReturn().getResponse().getCookie(OAuthCookies.SIGNUP_TICKET);
		return signup(ticket, ALL_AGREED).andExpect(status().isCreated()).andReturn().getResponse();
	}

	private MockHttpServletResponse emailSignup(String email) throws Exception {
		return mockMvc
			.perform(json(post("/api/auth/signup"),
					VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), PASSWORD)))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse();
	}

	private ResultActions withdraw(Cookie access, Cookie proof, String body) throws Exception {
		MockHttpServletRequestBuilder request = json(post("/api/users/me/withdrawal"), body).cookie(access);
		if (proof != null) {
			request.cookie(proof);
		}
		return mockMvc.perform(request);
	}

	private int countUsers(String email) {
		return jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class, email);
	}

	private long userId(String email) {
		return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
	}

	private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, String body) {
		return builder.contentType(MediaType.APPLICATION_JSON).header("X-Requested-With", "fetch").content(body);
	}

	private static String newEmail() {
		return "g-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
	}

	private static String newSub() {
		return "1" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
	}
}
