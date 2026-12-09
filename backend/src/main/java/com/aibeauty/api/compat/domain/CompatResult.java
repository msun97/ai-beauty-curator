package com.aibeauty.api.compat.domain;

import java.util.List;

/**
 * 상품 하나의 궁합 결과 (FR-REC-01, 02). 추천 결과의 score_breakdown으로 그대로 저장할 수 있다.
 *
 * @param totalScore 0~100 (소수 둘째 자리). 기피 성분 포함·데이터 부족이면 점수로 판정하지 않아 null
 * @param reason 카드에 보여줄 핵심 이유 한 줄
 * @param factors 항목별 점수와 근거 (Factor 순서)
 * @param avoided 들어 있는 기피 성분과 상품에 표기된 이름 (FR-REC-02)
 * @param notices 함께 보여줄 안내 (예: 민감한 편인데 기피 성분이 없을 때)
 */
public record CompatResult(
		long productId,
		Badge badge,
		Double totalScore,
		String reason,
		List<FactorScore> factors,
		List<AvoidedHit> avoided,
		List<String> notices) {

	public CompatResult {
		factors = List.copyOf(factors);
		avoided = List.copyOf(avoided);
		notices = List.copyOf(notices);
	}

	/**
	 * 항목 하나의 결과.
	 *
	 * @param available 계산에 넣었는지 (정보가 없으면 false, 점수·가중치는 0)
	 * @param score 0~100
	 * @param weight 실제로 쓴 가중치 (리뷰 표본이 적으면 줄어든 값)
	 * @param message 화면 근거 문구
	 */
	public record FactorScore(Factor factor, boolean available, double score, double weight, String message) {
	}

	/** @param rawName 상품 전성분에 표기된 이름 (표준명과 다를 수 있다) */
	public record AvoidedHit(long ingredientId, String standardName, String rawName) {
	}
}
