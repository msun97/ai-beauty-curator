package com.aibeauty.api.auth.domain;

import org.springframework.http.HttpStatus;

import com.aibeauty.api.global.error.ErrorCode;

/**
 * 회원·인증 도메인 오류 코드.
 */
public enum AuthErrorCode implements ErrorCode {

	REQUIRED_CONSENT_MISSING(HttpStatus.BAD_REQUEST, "필수 약관에 모두 동의해 주세요.", "agreements"),
	INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않아요."),
	/** 로그인한 상태에서 본인 확인용 비밀번호가 틀림 (회원 탈퇴 - FIX-012) */
	PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST, "비밀번호가 맞지 않아요.", "password"),
	/** 비밀번호가 있는 계정인데 본인 확인용 비밀번호를 보내지 않음 (회원 탈퇴) */
	PASSWORD_REQUIRED(HttpStatus.BAD_REQUEST, "비밀번호를 입력해 주세요.", "password"),
	/** 비밀번호가 없는(소셜 전용) 계정의 탈퇴: 구글 재인증을 하지 않았거나 시간(5분)이 지남 (FIX-010) */
	SOCIAL_REAUTH_REQUIRED(HttpStatus.BAD_REQUEST, "본인 확인을 위해 구글 계정으로 다시 인증해 주세요."),
	/** 소셜 가입 티켓이 없거나 만료(10분)·사용됨, 또는 그 사이 같은 이메일로 가입이 끝남 (FIX-010). 화면은 구글로 다시 시작하게 한다 */
	INVALID_SOCIAL_SIGNUP_TICKET(HttpStatus.BAD_REQUEST, "구글 계정 확인 시간이 지났어요. 구글로 다시 시작해 주세요."),
	/** 피부 정보 동의를 철회한 상태에서 궁합·추천 등 피부 정보가 필요한 기능을 요청함 (FIX-013) */
	SKIN_DATA_CONSENT_REQUIRED(HttpStatus.FORBIDDEN,
			"피부 정보 수집·이용에 동의해야 쓸 수 있는 기능이에요. 마이 화면에서 다시 동의해 주세요."),
	/** {0}: 최대 실패 횟수, {1}: 잠금 시간. 둘 다 설정값(app.auth.login)으로 채운다 */
	LOGIN_LOCKED(HttpStatus.TOO_MANY_REQUESTS,
			"로그인을 {0}번 잘못 시도해서 {1} 동안 로그인이 제한돼요. "
					+ "{1} 뒤에 다시 시도하거나, 비밀번호를 재설정하면 바로 로그인할 수 있어요."),
	INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "로그인이 만료됐어요. 다시 로그인해 주세요."),
	INVALID_RESET_TOKEN(HttpStatus.BAD_REQUEST, "링크가 만료됐거나 이미 사용됐어요. 비밀번호 찾기를 다시 진행해 주세요."),
	/** 인증 코드가 틀렸거나 만료됨 (FIX-008). 화면은 인증 코드 입력란에 붙인다 */
	INVALID_VERIFICATION_CODE(HttpStatus.BAD_REQUEST, "인증 코드가 맞지 않거나 만료됐어요. 메일의 코드를 다시 확인해 주세요.",
			"code"),
	/** {0}: 코드 입력 실패 허용 횟수 (app.auth.email-verification.max-failures) */
	VERIFICATION_ATTEMPTS_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS,
			"인증 코드를 {0}번 잘못 입력했어요. 인증 코드를 다시 받아 주세요."),
	/** 가입용 토큰이 없거나 만료(30분)·사용됨 (FIX-008). 화면은 이메일 인증 단계로 돌려보낸다 */
	INVALID_VERIFICATION_TOKEN(HttpStatus.BAD_REQUEST, "이메일 인증 시간이 지났어요. 이메일 인증을 다시 진행해 주세요.");

	private final HttpStatus status;
	private final String message;
	private final String field;

	AuthErrorCode(HttpStatus status, String message) {
		this(status, message, null);
	}

	/** field: 화면에서 이 오류를 붙일 입력 항목 (요청 필드명) */
	AuthErrorCode(HttpStatus status, String message, String field) {
		this.status = status;
		this.message = message;
		this.field = field;
	}

	@Override
	public HttpStatus status() {
		return status;
	}

	@Override
	public String message() {
		return message;
	}

	@Override
	public String field() {
		return field;
	}
}
