package com.aibeauty.api.compat.domain;

/** 궁합 점수 항목 (기획서 5.2). 화면 근거는 이 순서로 보여준다 (FR-REC-02) */
public enum Factor {
	/** 피부 고민 관련성 */
	CONCERN,
	/** 피부 타입 적합성 */
	SKIN_TYPE,
	/** 선호 성분 포함 */
	PREFERRED,
	/** 가격 조건 */
	PRICE,
	/** 리뷰 경향 (리뷰 분석 6주차 전까지는 항상 계산에서 뺀다) */
	REVIEW
}
