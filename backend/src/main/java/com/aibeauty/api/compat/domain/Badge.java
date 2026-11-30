package com.aibeauty.api.compat.domain;

/** 궁합 배지 (FR-REC-01). 코드는 DB CHECK 제약(ck_recommendation_items_badge)과 같다 */
public enum Badge {
	/** 잘 맞아요 */
	GOOD("잘 맞아요"),
	/** 확인 필요 */
	CHECK("확인 필요"),
	/** 기피 성분 포함 (점수와 관계없이) */
	AVOID("기피 성분 포함"),
	/** 데이터 부족 (궁합을 판단하지 않음) */
	NO_DATA("데이터 부족");

	private final String label;

	Badge(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
