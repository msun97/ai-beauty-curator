package com.aibeauty.api.profile.domain;

/**
 * 피부 프로필 입력 규칙 (FR-PRF-01~03, docs/skin-classification.md).
 * 화면 안내와 서버 검증이 같은 값을 쓰도록 선택지 API로도 내려준다.
 */
public final class SkinProfileRules {

	/** 피부 고민은 최대 3개 (FR-PRF-01) */
	public static final int MAX_CONCERNS = 3;
	/** 기피 성분은 최대 20개 (FR-PRF-02) */
	public static final int MAX_AVOIDED_INGREDIENTS = 20;
	/** 선호 성분은 최대 10개 (FR-PRF-03) */
	public static final int MAX_PREFERRED_INGREDIENTS = 10;
	/** 예산 한 칸의 최대값(원). 화장품 가격대로 충분하고, 잘못 입력한 큰 값을 막는다 */
	public static final int MAX_BUDGET = 1_000_000;

	/** 민감성 여부 질문의 설명 (피부 타입과 별도로 받는다) */
	public static final String SENSITIVE_DESCRIPTION = "새 제품을 쓰면 따가움이나 붉어짐이 쉽게 생기는 편이에요";

	private SkinProfileRules() {
	}
}
