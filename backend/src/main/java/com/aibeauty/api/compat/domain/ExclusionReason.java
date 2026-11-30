package com.aibeauty.api.compat.domain;

/**
 * 추천 후보에서 빼는 이유 (FR-REC-03·04·06, docs/scoring.md 제외 정책).
 * 선언 순서가 판정 순서다. 한 상품은 처음 걸린 이유 하나로만 센다.
 * 숨긴(판매 중단 등) 상품은 후보에 처음부터 넣지 않아 여기 없다.
 */
public enum ExclusionReason {

	/** 내 기피 성분이 들어 있음 (점수 계산기의 AVOID와 같은 기준) */
	AVOIDED_INGREDIENT("기피 성분이 포함된 제품 %d개를 제외했어요"),
	/** "관심 없어요"를 누른 상품 (다시 누르기 전까지 계속 뺀다) */
	NOT_INTERESTED("관심 없어요 표시한 제품 %d개를 제외했어요"),
	/** 전성분이 부족하거나 확인 안 된 성분이 있음 (숨은 기피 성분이 있을 수 있어 추천하지 않는다) */
	INSUFFICIENT_DATA("성분 정보가 부족한 제품 %d개는 추천하지 않았어요");

	private final String messageFormat;

	ExclusionReason(String messageFormat) {
		this.messageFormat = messageFormat;
	}

	/** 화면 안내 문구 (FR-REC-04) */
	public String message(int count) {
		return messageFormat.formatted(count);
	}
}
