package com.aibeauty.api.review.domain;

import org.springframework.http.HttpStatus;

import com.aibeauty.api.global.error.ErrorCode;

/** 리뷰 도메인 오류 코드 */
public enum ReviewErrorCode implements ErrorCode {

	/** 파일이 비었거나 UTF-8이 아님 (엑셀의 기본 저장 형식은 UTF-8이 아닐 수 있다) */
	INVALID_REVIEW_FILE(HttpStatus.BAD_REQUEST, "리뷰 파일을 읽을 수 없어요. 탭으로 구분한 UTF-8 텍스트 파일(.tsv)로 저장해 주세요.", "file"),
	/** 리뷰 분석이 이미 실행 중 (FR-ADM-07). 같은 리뷰를 두 번 분석하지 않도록 끝난 뒤 다시 요청한다 */
	ANALYSIS_ALREADY_RUNNING(HttpStatus.CONFLICT, "리뷰 분석이 이미 실행 중이에요. 끝난 뒤 다시 시도해 주세요.", null);

	private final HttpStatus status;
	private final String message;
	private final String field;

	ReviewErrorCode(HttpStatus status, String message, String field) {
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
