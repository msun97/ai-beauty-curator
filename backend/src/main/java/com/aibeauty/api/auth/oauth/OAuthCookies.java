package com.aibeauty.api.auth.oauth;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import com.aibeauty.api.global.security.AuthProperties;

import jakarta.servlet.http.HttpServletResponse;

/**
 * 소셜 로그인 중간 상태를 담는 HttpOnly 쿠키 (FIX-010). 로그인 토큰 쿠키(AuthCookies)와 같은 속성을 쓰고,
 * 필요한 경로로만 보내지게 경로를 좁힌다.
 * SameSite=Lax라 구글에서 돌아오는 최상위 GET 이동에는 state 쿠키가 함께 온다.
 */
@Component
public class OAuthCookies {

	/** 구글로 보낼 때 만든 state·PKCE verifier·nonce·목적·돌아갈 화면 */
	public static final String STATE = "oauth_state";
	/** 첫 로그인 후 약관 동의까지 쓰는 1회용 가입 티켓 */
	public static final String SIGNUP_TICKET = "oauth_signup";
	/** 비밀번호 없는 계정의 탈퇴 전 재인증 확인 값 */
	public static final String WITHDRAWAL_REAUTH = "withdrawal_reauth";

	static final String OAUTH_PATH = "/api/auth/oauth";
	static final String WITHDRAWAL_PATH = "/api/users/me/withdrawal";

	private final AuthProperties properties;

	public OAuthCookies(AuthProperties properties) {
		this.properties = properties;
	}

	public void writeState(HttpServletResponse response, String value, Duration ttl) {
		add(response, STATE, value, OAUTH_PATH, ttl);
	}

	public void clearState(HttpServletResponse response) {
		add(response, STATE, "", OAUTH_PATH, Duration.ZERO);
	}

	public void writeSignupTicket(HttpServletResponse response, String token, Duration ttl) {
		add(response, SIGNUP_TICKET, token, OAUTH_PATH, ttl);
	}

	public void clearSignupTicket(HttpServletResponse response) {
		add(response, SIGNUP_TICKET, "", OAUTH_PATH, Duration.ZERO);
	}

	public void writeWithdrawalReauth(HttpServletResponse response, String value, Duration ttl) {
		add(response, WITHDRAWAL_REAUTH, value, WITHDRAWAL_PATH, ttl);
	}

	public void clearWithdrawalReauth(HttpServletResponse response) {
		add(response, WITHDRAWAL_REAUTH, "", WITHDRAWAL_PATH, Duration.ZERO);
	}

	private void add(HttpServletResponse response, String name, String value, String path, Duration maxAge) {
		ResponseCookie cookie = ResponseCookie.from(name, value)
			.httpOnly(true)
			.secure(properties.cookie().secure())
			.sameSite("Lax")
			.path(path)
			.maxAge(maxAge)
			.build();
		response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
	}
}
