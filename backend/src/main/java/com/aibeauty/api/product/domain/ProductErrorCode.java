package com.aibeauty.api.product.domain;

import org.springframework.http.HttpStatus;

import com.aibeauty.api.global.error.ErrorCode;

/** 상품 관리 오류 코드 (FR-ADM-01) */
public enum ProductErrorCode implements ErrorCode {

	/** 브랜드+상품명은 상품을 구분하는 자연키라 겹칠 수 없다 */
	PRODUCT_DUPLICATE(HttpStatus.CONFLICT, "같은 브랜드에 같은 이름의 상품이 이미 있어요.", "name"),
	UNKNOWN_CATEGORY(HttpStatus.BAD_REQUEST, "카테고리를 다시 골라 주세요.", "categoryCode"),
	UNKNOWN_CONCERN(HttpStatus.BAD_REQUEST, "피부 고민을 다시 골라 주세요.", "concernCodes"),
	INGREDIENT_NAME_TOO_LONG(HttpStatus.BAD_REQUEST, "성분 이름 하나가 너무 길어요. 쉼표로 나눴는지 확인해 주세요.", "ingredients");

	private final HttpStatus status;
	private final String message;
	private final String field;

	ProductErrorCode(HttpStatus status, String message, String field) {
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
