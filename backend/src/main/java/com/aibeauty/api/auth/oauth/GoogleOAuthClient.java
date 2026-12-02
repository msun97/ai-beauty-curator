package com.aibeauty.api.auth.oauth;

import java.net.URI;

/**
 * 구글 OpenID Connect (FIX-010). 테스트에서는 가짜 구현으로 바꿔 끼운다.
 */
public interface GoogleOAuthClient {

	/**
	 * 구글 로그인 화면 주소 (Authorization Code + PKCE).
	 * @param selectAccount true면 이미 로그인된 구글 계정이 있어도 계정 선택 화면을 보여준다 (재인증)
	 */
	URI authorizationUri(String state, String codeChallenge, String nonce, boolean selectAccount);

	/**
	 * 인가 코드를 토큰으로 바꾸고 id_token을 검증해 계정 정보를 돌려준다.
	 * 서명·발급자·대상(client_id)·만료·nonce 중 하나라도 맞지 않거나 구글 호출이 실패하면 {@link GoogleOAuthException}.
	 */
	GoogleIdentity exchange(String code, String codeVerifier, String nonce);

	/**
	 * @param subject 구글 계정의 변하지 않는 식별자 (sub)
	 * @param email 구글 계정 이메일 (소문자로 정규화 전 원문)
	 * @param emailVerified 구글이 이메일 소유를 확인했는지 (email_verified)
	 */
	record GoogleIdentity(String subject, String email, boolean emailVerified) {
	}

	class GoogleOAuthException extends RuntimeException {

		public GoogleOAuthException(String message) {
			super(message);
		}

		public GoogleOAuthException(String message, Throwable cause) {
			super(message, cause);
		}
	}
}
