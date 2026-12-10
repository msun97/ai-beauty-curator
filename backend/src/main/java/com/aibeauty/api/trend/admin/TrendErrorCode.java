package com.aibeauty.api.trend.admin;

import org.springframework.http.HttpStatus;

import com.aibeauty.api.global.error.ErrorCode;

/** 트렌드 키워드 그룹 관리 오류 코드 (FR-ADM-09) */
public enum TrendErrorCode implements ErrorCode {

	GROUP_NAME_DUPLICATE(HttpStatus.CONFLICT, "같은 이름의 키워드 그룹이 이미 있어요.", "groupName"),
	TARGET_DUPLICATE(HttpStatus.CONFLICT, "이 대상에는 이미 키워드 그룹이 있어요. 기존 그룹을 고쳐 주세요.", "targetId"),
	TARGET_NOT_FOUND(HttpStatus.BAD_REQUEST, "대상 상품·성분을 다시 골라 주세요.", "targetId"),
	/** 기준 키워드는 모든 수집 요청의 상대값 보정에 쓰여, 바꾸면 이전 수집과 비교할 수 없게 된다 */
	ANCHOR_NOT_EDITABLE(HttpStatus.BAD_REQUEST, "기준 키워드 그룹은 고칠 수 없어요.", null);

	private final HttpStatus status;
	private final String message;
	private final String field;

	TrendErrorCode(HttpStatus status, String message, String field) {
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
