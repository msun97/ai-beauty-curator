package com.aibeauty.api.compare.domain;

import org.springframework.http.HttpStatus;

import com.aibeauty.api.global.error.ErrorCode;

/** 비교 목록 오류 코드 (FR-CMP-01). 없거나 숨긴 상품은 CommonErrorCode.NOT_FOUND를 쓴다 */
public enum CompareErrorCode implements ErrorCode {

	/** {0}: 최대 개수 (CompareListService.MAX_ITEMS) */
	COMPARE_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "비교 목록에는 최대 {0}개까지 담을 수 있어요. 다른 상품을 빼고 담아 주세요.");

	private final HttpStatus status;
	private final String message;

	CompareErrorCode(HttpStatus status, String message) {
		this.status = status;
		this.message = message;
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
		return null;
	}
}
