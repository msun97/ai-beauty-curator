package com.aibeauty.api.auth.oauth;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.aibeauty.api.auth.oauth.OAuthState.Intent;

class OAuthStateTest {

	@Test
	@DisplayName("쿠키 값으로 바꿨다가 되읽어도 같은 값이다")
	void cookieRoundTrip() {
		OAuthState state = OAuthState.create(Intent.REAUTH, "/products/1?tab=review");

		assertThat(OAuthState.fromCookieValue(state.toCookieValue())).contains(state);
	}

	@Test
	@DisplayName("PKCE challenge는 base64url(SHA-256(verifier))")
	void codeChallenge() throws Exception {
		OAuthState state = OAuthState.create(Intent.LOGIN, "/");
		byte[] digest = MessageDigest.getInstance("SHA-256")
			.digest(state.codeVerifier().getBytes(StandardCharsets.US_ASCII));

		assertThat(state.codeChallenge()).isEqualTo(Base64.getUrlEncoder().withoutPadding().encodeToString(digest));
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "x", "LOGIN.a.b", "NOPE.a.b.c.Lw", "LOGIN..b.c.Lw", "LOGIN.a.b.c.!!!" })
	@DisplayName("깨진 쿠키 값은 없는 것으로 본다")
	void brokenCookie(String value) {
		assertThat(OAuthState.fromCookieValue(value)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "//evil.test", "/\\evil.test", "https://evil.test", "evil", "/a b", "/한글", "/a\\b" })
	@DisplayName("다른 사이트로 갈 수 있거나 인코딩되지 않은 경로는 홈으로 바꾼다")
	void unsafeRedirect(String path) {
		assertThat(OAuthState.safeRedirectPath(path)).isEqualTo("/");
	}

	@ParameterizedTest
	@ValueSource(strings = { "/", "/products/1", "/search?q=%ED%81%AC%EB%A6%BC&page=2" })
	void safeRedirect(String path) {
		assertThat(OAuthState.safeRedirectPath(path)).isEqualTo(path);
	}
}
