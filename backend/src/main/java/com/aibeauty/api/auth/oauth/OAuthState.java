package com.aibeauty.api.auth.oauth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Optional;

import com.aibeauty.api.global.security.TokenGenerator;

/**
 * 구글로 보낼 때 만들어 state 쿠키에 담는 값 (FIX-010).
 * 쿠키는 HttpOnly이고, 돌아올 때 쿼리의 state와 쿠키의 state가 같아야 한다 (CSRF·로그인 바꿔치기 방지).
 * PKCE verifier는 쿠키에만 있고 구글에는 해시(challenge)만 보낸다.
 *
 * @param redirectPath 로그인 후 돌아갈 프론트 화면 경로 (검증된 "/"로 시작하는 상대 경로)
 */
public record OAuthState(Intent intent, String state, String codeVerifier, String nonce, String redirectPath) {

	public enum Intent {
		/** 로그인·가입 */
		LOGIN,
		/** 비밀번호 없는 계정의 탈퇴 전 본인 확인 */
		REAUTH
	}

	private static final String SEPARATOR = ".";
	private static final int MAX_REDIRECT_LENGTH = 512;

	public static OAuthState create(Intent intent, String redirectPath) {
		return new OAuthState(intent, TokenGenerator.newToken(), TokenGenerator.newToken(), TokenGenerator.newToken(),
				safeRedirectPath(redirectPath));
	}

	/** S256: base64url(SHA-256(verifier)) */
	public String codeChallenge() {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(codeVerifier.getBytes(StandardCharsets.US_ASCII));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", e);
		}
	}

	/** 쿠키 값. base64url 값에는 '.'이 없어 구분자로 쓴다 */
	public String toCookieValue() {
		return String.join(SEPARATOR, intent.name(), state, codeVerifier, nonce,
				Base64.getUrlEncoder().withoutPadding().encodeToString(redirectPath.getBytes(StandardCharsets.UTF_8)));
	}

	public static Optional<OAuthState> fromCookieValue(String value) {
		if (value == null || value.isBlank()) {
			return Optional.empty();
		}
		String[] parts = value.split("\\.", -1);
		if (parts.length != 5) {
			return Optional.empty();
		}
		try {
			Intent intent = Intent.valueOf(parts[0]);
			String redirect = new String(Base64.getUrlDecoder().decode(parts[4]), StandardCharsets.UTF_8);
			if (parts[1].isEmpty() || parts[2].isEmpty() || parts[3].isEmpty()) {
				return Optional.empty();
			}
			return Optional.of(new OAuthState(intent, parts[1], parts[2], parts[3], safeRedirectPath(redirect)));
		}
		catch (IllegalArgumentException e) {
			return Optional.empty();
		}
	}

	/** 쿼리의 state와 시간 차 없이 비교한다 */
	public boolean matches(String queryState) {
		return queryState != null && MessageDigest.isEqual(state.getBytes(StandardCharsets.UTF_8),
				queryState.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * 다른 사이트로 보내는 열린 리다이렉트를 막는다: "/"로 시작하는 같은 사이트 경로만 허용하고
	 * ("//host", "/\host" 제외), 아니면 홈("/")으로 보낸다. 로그인 화면의 ?next= 처리와 같은 규칙.
	 */
	static String safeRedirectPath(String path) {
		if (path == null || path.isEmpty() || path.length() > MAX_REDIRECT_LENGTH || !path.startsWith("/")
				|| path.startsWith("//") || path.startsWith("/\\")) {
			return "/";
		}
		for (int i = 0; i < path.length(); i++) {
			char c = path.charAt(i);
			// 프론트는 next를 URL 인코딩해 보내므로, 인코딩된 형태(공백·한글 없는 ASCII)만 받는다
			if (c <= 0x20 || c >= 0x7f || c == '\\') {
				return "/";
			}
		}
		return path;
	}
}
