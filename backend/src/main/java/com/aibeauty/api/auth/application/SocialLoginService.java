package com.aibeauty.api.auth.application;

import java.net.URI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.aibeauty.api.auth.application.SocialAccountService.Failed;
import com.aibeauty.api.auth.application.SocialAccountService.Resolution;
import com.aibeauty.api.auth.domain.SocialProvider;
import com.aibeauty.api.auth.oauth.GoogleOAuthClient;
import com.aibeauty.api.auth.oauth.GoogleOAuthClient.GoogleIdentity;
import com.aibeauty.api.auth.oauth.GoogleOAuthClient.GoogleOAuthException;
import com.aibeauty.api.auth.oauth.OAuthState;
import com.aibeauty.api.auth.oauth.OAuthState.Intent;
import com.aibeauty.api.auth.oauth.SocialLoginError;
import com.aibeauty.api.global.security.OAuthProperties;

/**
 * 구글 로그인 흐름 (FIX-010, ADR-005). 구글 호출은 DB 트랜잭션 밖에서 하고, DB 작업은 {@link SocialAccountService}에 맡긴다.
 */
@Service
public class SocialLoginService {

	private static final Logger log = LoggerFactory.getLogger(SocialLoginService.class);

	private final GoogleOAuthClient googleClient;
	private final SocialAccountService socialAccountService;
	private final OAuthProperties properties;

	public SocialLoginService(GoogleOAuthClient googleClient, SocialAccountService socialAccountService,
			OAuthProperties properties) {
		this.googleClient = googleClient;
		this.socialAccountService = socialAccountService;
		this.properties = properties;
	}

	public boolean enabled() {
		return properties.google().enabled();
	}

	/** 구글로 보낼 주소와 state 쿠키에 담을 값 */
	public Start start(Intent intent, String redirectPath) {
		OAuthState state = OAuthState.create(intent, redirectPath);
		URI uri = googleClient.authorizationUri(state.state(), state.codeChallenge(), state.nonce(),
				intent == Intent.REAUTH);
		return new Start(uri, state);
	}

	/**
	 * 구글에서 돌아온 요청 처리.
	 * @param state state 쿠키 값을 읽은 것 (없거나 깨졌으면 null)
	 * @param providerError 구글이 보낸 error 파라미터 (사용자가 취소하면 access_denied)
	 */
	public Resolution callback(OAuthState state, String queryState, String code, String providerError) {
		if (state == null || !state.matches(queryState)) {
			return new Failed(SocialLoginError.INVALID_STATE);
		}
		if (providerError != null) {
			return new Failed("access_denied".equals(providerError) ? SocialLoginError.CANCELLED
					: SocialLoginError.PROVIDER_ERROR);
		}
		if (code == null || code.isBlank()) {
			return new Failed(SocialLoginError.PROVIDER_ERROR);
		}

		GoogleIdentity identity;
		try {
			identity = googleClient.exchange(code, state.codeVerifier(), state.nonce());
		}
		catch (GoogleOAuthException e) {
			log.warn("구글 로그인 실패: {}", e.getMessage());
			return new Failed(SocialLoginError.PROVIDER_ERROR);
		}
		return state.intent() == Intent.REAUTH
				? socialAccountService.resolveForReauth(SocialProvider.GOOGLE, identity)
				: socialAccountService.resolveForLogin(SocialProvider.GOOGLE, identity);
	}

	public record Start(URI authorizationUri, OAuthState state) {
	}
}
