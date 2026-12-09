package com.aibeauty.api.global.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 소셜 로그인 설정 (app.auth.oauth, FIX-010, ADR-005).
 *
 * @param frontendBaseUrl 콜백 처리 후 돌려보낼 프론트엔드 주소 (FRONTEND_BASE_URL)
 * @param stateTtl 구글로 보낸 뒤 돌아올 때까지 허용 시간 (state·PKCE 쿠키 유효 시간)
 * @param signupTicketTtl 첫 로그인 후 약관 동의까지 허용 시간
 * @param reauthTtl 탈퇴 전 재인증 후 탈퇴까지 허용 시간 (비밀번호 없는 계정)
 */
@ConfigurationProperties(prefix = "app.auth.oauth")
public record OAuthProperties(String frontendBaseUrl, Duration stateTtl, Duration signupTicketTtl,
		Duration reauthTtl, Google google) {

	public OAuthProperties {
		if (frontendBaseUrl == null || frontendBaseUrl.isBlank()) {
			frontendBaseUrl = "http://localhost:3100";
		}
		frontendBaseUrl = frontendBaseUrl.replaceAll("/+$", "");
		stateTtl = stateTtl == null ? Duration.ofMinutes(10) : stateTtl;
		signupTicketTtl = signupTicketTtl == null ? Duration.ofMinutes(10) : signupTicketTtl;
		reauthTtl = reauthTtl == null ? Duration.ofMinutes(5) : reauthTtl;
		google = google == null ? new Google(null, null, null, null, null, null) : google;
	}

	/**
	 * 구글 OAuth 클라이언트 (Google Cloud Console의 "웹 애플리케이션" 클라이언트).
	 * clientId가 비어 있으면 구글 로그인을 끈다 (시작 요청은 프론트 로그인 화면으로 오류와 함께 돌려보냄).
	 *
	 * @param clientId GOOGLE_CLIENT_ID
	 * @param clientSecret GOOGLE_CLIENT_SECRET. 로그와 예외 메시지에 남기지 않는다
	 * @param redirectUri 콘솔에 등록한 승인된 리디렉션 URI. 브라우저가 프론트 도메인으로만 요청하므로
	 *        프론트 도메인의 /api/auth/oauth/google/callback (Next.js rewrites로 백엔드에 전달)
	 */
	public record Google(String clientId, String clientSecret, String redirectUri, String authorizationUri,
			String tokenUri, String jwkSetUri) {

		public Google {
			authorizationUri = blankTo(authorizationUri, "https://accounts.google.com/o/oauth2/v2/auth");
			tokenUri = blankTo(tokenUri, "https://oauth2.googleapis.com/token");
			jwkSetUri = blankTo(jwkSetUri, "https://www.googleapis.com/oauth2/v3/certs");
			redirectUri = blankTo(redirectUri, "http://localhost:3100/api/auth/oauth/google/callback");
		}

		public boolean enabled() {
			return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
		}

		private static String blankTo(String value, String fallback) {
			return value == null || value.isBlank() ? fallback : value;
		}
	}
}
