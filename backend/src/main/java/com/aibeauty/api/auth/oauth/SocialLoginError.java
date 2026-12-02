package com.aibeauty.api.auth.oauth;

/**
 * 소셜 로그인 콜백 실패 코드 (FIX-010). 콜백은 브라우저 이동이라 JSON 대신
 * 프론트 화면으로 리다이렉트하며 ?error=코드 로 전달한다. 안내 문구는 프론트가 코드별로 정한다.
 */
public enum SocialLoginError {
	/** 구글 화면에서 사용자가 취소함 */
	CANCELLED,
	/** state 쿠키가 없거나 맞지 않음 (시간 초과, 다른 탭에서 다시 시작, 위조 요청) */
	INVALID_STATE,
	/** 구글 호출·id_token 검증 실패 */
	PROVIDER_ERROR,
	/** 구글이 이메일 소유를 확인하지 않은 계정 (가입·자동 연결 불가) */
	EMAIL_NOT_VERIFIED,
	/** 같은 이메일의 회원에 이미 다른 구글 계정이 연결돼 있음 */
	ACCOUNT_CONFLICT,
	/** 재인증: 이 구글 계정이 연결된 회원이 없음 */
	NOT_LINKED,
	/** 서버에 구글 로그인이 설정되지 않음 */
	UNAVAILABLE
}
