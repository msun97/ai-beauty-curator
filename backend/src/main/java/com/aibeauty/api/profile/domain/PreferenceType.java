package com.aibeauty.api.profile.domain;

/**
 * 선호·기피 성분 구분 (FR-PRF-02, 03). 코드는 DB CHECK 제약(ck_user_ingredient_preferences_type)과 같아야 한다.
 */
public enum PreferenceType {

	/** 선호 성분: 궁합 점수의 "선호 성분" 항목에 쓰인다 */
	PREFERRED("선호 성분", SkinProfileRules.MAX_PREFERRED_INGREDIENTS),
	/** 기피 성분: 들어 있는 상품은 추천 후보에서 뺀다 (감점이 아니라 제외 - 기획서 5.3) */
	AVOIDED("기피 성분", SkinProfileRules.MAX_AVOIDED_INGREDIENTS);

	private final String label;
	private final int limit;

	PreferenceType(String label, int limit) {
		this.label = label;
		this.limit = limit;
	}

	/** 오류 문구에 쓰는 목록 이름 */
	public String label() {
		return label;
	}

	public int limit() {
		return limit;
	}
}
