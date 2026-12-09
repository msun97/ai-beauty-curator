package com.aibeauty.api.compat.domain;

/**
 * 추천 상품에 남기는 피드백 (FR-REC-06, docs/scoring.md 7장 피드백).
 * 상품마다 하나만 남는다.
 */
public enum FeedbackType {

	/** 관심 있어요. 지금은 저장만 한다 */
	INTERESTED,
	/** 관심 없어요. 취소하기 전까지 다음 추천부터 뺀다 (ExclusionReason.NOT_INTERESTED) */
	NOT_INTERESTED
}
