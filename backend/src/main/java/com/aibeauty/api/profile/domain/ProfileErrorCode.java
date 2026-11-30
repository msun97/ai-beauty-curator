package com.aibeauty.api.profile.domain;

import org.springframework.http.HttpStatus;

import com.aibeauty.api.global.error.ErrorCode;

/**
 * 피부 프로필·선호/기피 성분 오류 코드 (FR-PRF-02, 03). 없는 성분은 CommonErrorCode.NOT_FOUND를 쓴다.
 */
public enum ProfileErrorCode implements ErrorCode {

	/** {0}: 목록 이름(선호 성분/기피 성분), {1}: 최대 개수 (SkinProfileRules) */
	PREFERENCE_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST, "{0}은 최대 {1}개까지 등록할 수 있어요. 다른 성분을 빼고 다시 등록해 주세요."),
	/**
	 * 이미 반대쪽 목록에 있는 성분 (같은 성분을 선호와 기피에 동시에 둘 수 없음 - FR-PRF-03).
	 * 기피 성분은 추천에서 상품을 빼는 조건이라 몰래 옮기지 않고 사용자가 직접 빼게 한다. {0}: 이미 있는 목록 이름
	 */
	PREFERENCE_CONFLICT(HttpStatus.CONFLICT, "이미 {0}에 등록된 성분이에요. {0}에서 먼저 빼 주세요.");

	private final HttpStatus status;
	private final String message;

	ProfileErrorCode(HttpStatus status, String message) {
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
}
