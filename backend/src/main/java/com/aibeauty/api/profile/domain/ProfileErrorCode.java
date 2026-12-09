package com.aibeauty.api.profile.domain;

import org.springframework.http.HttpStatus;

import com.aibeauty.api.global.error.ErrorCode;

/**
 * 피부 프로필·선호/기피 성분 오류 코드 (FR-PRF-01~04). 없는 성분은 CommonErrorCode.NOT_FOUND를 쓴다.
 * field가 있는 오류는 화면이 해당 입력란 아래에 문구를 붙인다 (요청 필드명과 같게 둔다).
 */
public enum ProfileErrorCode implements ErrorCode {

	/** 피부 프로필을 아직 입력하지 않음. 화면은 이 코드를 보고 프로필 입력(온보딩)으로 보낸다 */
	SKIN_PROFILE_NOT_FOUND(HttpStatus.NOT_FOUND, "피부 프로필을 아직 입력하지 않았어요."),
	/** 없는 고민 코드이거나 같은 고민을 두 번 보냄 */
	INVALID_CONCERN(HttpStatus.BAD_REQUEST, "피부 고민을 다시 선택해 주세요.", "concerns"),
	/** 없는 카테고리 코드이거나 같은 카테고리를 두 번 보냄 */
	INVALID_CATEGORY(HttpStatus.BAD_REQUEST, "관심 카테고리를 다시 선택해 주세요.", "interestCategories"),
	/** 최소 예산이 최대 예산보다 큼 */
	INVALID_BUDGET_RANGE(HttpStatus.BAD_REQUEST, "최소 예산이 최대 예산보다 클 수 없어요.", "budgetMax"),
	/** {0}: 목록 이름(선호 성분/기피 성분), {1}: 최대 개수 (SkinProfileRules) */
	PREFERENCE_LIMIT_EXCEEDED(HttpStatus.BAD_REQUEST, "{0}은 최대 {1}개까지 등록할 수 있어요. 다른 성분을 빼고 다시 등록해 주세요."),
	/**
	 * 이미 반대쪽 목록에 있는 성분 (같은 성분을 선호와 기피에 동시에 둘 수 없음 - FR-PRF-03).
	 * 기피 성분은 추천에서 상품을 빼는 조건이라 몰래 옮기지 않고 사용자가 직접 빼게 한다. {0}: 이미 있는 목록 이름
	 */
	PREFERENCE_CONFLICT(HttpStatus.CONFLICT, "이미 {0}에 등록된 성분이에요. {0}에서 먼저 빼 주세요.");

	private final HttpStatus status;
	private final String message;
	private final String field;

	ProfileErrorCode(HttpStatus status, String message) {
		this(status, message, null);
	}

	ProfileErrorCode(HttpStatus status, String message, String field) {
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
