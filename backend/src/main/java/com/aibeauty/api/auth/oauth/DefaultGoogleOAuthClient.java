package com.aibeauty.api.auth.oauth;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import com.aibeauty.api.global.security.OAuthProperties;

/**
 * 구글 OpenID Connect 호출. 토큰 교환은 서버 간 통신이고, id_token은 구글 공개키(JWKS)로 서명까지 검증한다.
 * client_secret과 토큰은 로그·예외 메시지에 남기지 않는다.
 */
@Component
public class DefaultGoogleOAuthClient implements GoogleOAuthClient {

	/** 구글은 두 형식의 발급자를 모두 쓴다 */
	private static final List<String> ISSUERS = List.of("https://accounts.google.com", "accounts.google.com");

	private final OAuthProperties.Google properties;
	private final RestClient restClient;
	private volatile JwtDecoder idTokenDecoder;

	public DefaultGoogleOAuthClient(OAuthProperties properties) {
		this.properties = properties.google();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
		factory.setReadTimeout(Duration.ofSeconds(10));
		this.restClient = RestClient.builder().requestFactory(factory).build();
	}

	@Override
	public URI authorizationUri(String state, String codeChallenge, String nonce, boolean selectAccount) {
		UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(properties.authorizationUri())
			.queryParam("response_type", "code")
			.queryParam("client_id", properties.clientId())
			.queryParam("redirect_uri", properties.redirectUri())
			.queryParam("scope", "openid email profile")
			.queryParam("state", state)
			.queryParam("nonce", nonce)
			.queryParam("code_challenge", codeChallenge)
			.queryParam("code_challenge_method", "S256");
		if (selectAccount) {
			builder.queryParam("prompt", "select_account");
		}
		return builder.encode().build().toUri();
	}

	@Override
	public GoogleIdentity exchange(String code, String codeVerifier, String nonce) {
		Jwt idToken = decode(requestIdToken(code, codeVerifier));
		if (!nonce.equals(idToken.getClaimAsString("nonce"))) {
			throw new GoogleOAuthException("id_token nonce 불일치");
		}
		String subject = idToken.getSubject();
		String email = idToken.getClaimAsString("email");
		if (subject == null || subject.isBlank() || email == null || email.isBlank()) {
			throw new GoogleOAuthException("id_token에 sub 또는 email이 없음");
		}
		return new GoogleIdentity(subject, email, Boolean.TRUE.equals(emailVerified(idToken)));
	}

	private String requestIdToken(String code, String codeVerifier) {
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("grant_type", "authorization_code");
		form.add("code", code);
		form.add("code_verifier", codeVerifier);
		form.add("client_id", properties.clientId());
		form.add("client_secret", properties.clientSecret());
		form.add("redirect_uri", properties.redirectUri());
		Map<?, ?> response;
		try {
			response = restClient.post()
				.uri(properties.tokenUri())
				.contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.body(form)
				.retrieve()
				.body(Map.class);
		}
		catch (RestClientException e) {
			// 응답 본문에 토큰이 있을 수 있어 예외 종류만 남긴다
			throw new GoogleOAuthException("구글 토큰 교환 실패: " + e.getClass().getSimpleName());
		}
		Object idToken = response == null ? null : response.get("id_token");
		if (!(idToken instanceof String value) || value.isBlank()) {
			throw new GoogleOAuthException("구글 토큰 응답에 id_token이 없음");
		}
		return value;
	}

	private Jwt decode(String idToken) {
		try {
			return decoder().decode(idToken);
		}
		catch (JwtException e) {
			throw new GoogleOAuthException("id_token 검증 실패: " + e.getMessage());
		}
	}

	/** 구글은 email_verified를 boolean 또는 문자열로 줄 수 있다 */
	private static Boolean emailVerified(Jwt idToken) {
		Object value = idToken.getClaims().get("email_verified");
		if (value instanceof Boolean b) {
			return b;
		}
		return value != null && Boolean.parseBoolean(value.toString());
	}

	/** 구글 로그인을 켠 경우에만 만든다. 공개키는 Nimbus가 받아서 캐시한다 */
	private JwtDecoder decoder() {
		JwtDecoder decoder = idTokenDecoder;
		if (decoder == null) {
			synchronized (this) {
				if (idTokenDecoder == null) {
					NimbusJwtDecoder nimbus = NimbusJwtDecoder.withJwkSetUri(properties.jwkSetUri()).build();
					nimbus.setJwtValidator(new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(),
							issuerValidator(), audienceValidator(properties.clientId())));
					idTokenDecoder = nimbus;
				}
				decoder = idTokenDecoder;
			}
		}
		return decoder;
	}

	private static OAuth2TokenValidator<Jwt> issuerValidator() {
		return jwt -> jwt.getIssuer() != null && ISSUERS.contains(jwt.getIssuer().toString())
				? OAuth2TokenValidatorResult.success()
				: OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "발급자 불일치", null));
	}

	private static OAuth2TokenValidator<Jwt> audienceValidator(String clientId) {
		return jwt -> jwt.getAudience() != null && jwt.getAudience().contains(clientId)
				? OAuth2TokenValidatorResult.success()
				: OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "대상(aud) 불일치", null));
	}
}
