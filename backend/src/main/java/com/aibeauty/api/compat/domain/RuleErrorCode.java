package com.aibeauty.api.compat.domain;

import org.springframework.http.HttpStatus;

import com.aibeauty.api.global.error.ErrorCode;

/**
 * 궁합 점수 규칙 버전 관리 오류 코드 (FR-ADM-08). field가 있는 오류는 화면이 해당 입력란 아래에 문구를 붙인다.
 */
public enum RuleErrorCode implements ErrorCode {

	/** {0}: 지금 합 */
	INVALID_RULE_WEIGHTS(HttpStatus.BAD_REQUEST, "가중치의 합이 100이어야 해요. (지금 {0})", "weights"),
	RULE_VERSION_DUPLICATE(HttpStatus.CONFLICT, "이미 있는 버전 이름이에요.", "version");

	private final HttpStatus status;
	private final String message;
	private final String field;

	RuleErrorCode(HttpStatus status, String message, String field) {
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
