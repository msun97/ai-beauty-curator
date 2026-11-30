package com.aibeauty.api.compat.domain;

/**
 * 궁합 점수 규칙 한 버전 (rule_versions, FR-REC-07). 값의 뜻은 V14 마이그레이션과 docs/scoring.md 참고.
 *
 * @param id 규칙 버전 ID (추천 결과에 함께 저장해 같은 결과를 재현한다)
 */
public record ScoringRule(long id, String version, Weights weights, Thresholds thresholds) {

	/** 항목별 가중치 (합 100) */
	public record Weights(double concern, double skinType, double preferred, double price, double review) {

		public double of(Factor factor) {
			return switch (factor) {
				case CONCERN -> concern;
				case SKIN_TYPE -> skinType;
				case PREFERRED -> preferred;
				case PRICE -> price;
				case REVIEW -> review;
			};
		}
	}

	/**
	 * 판정 기준과 항목별 보정값.
	 *
	 * @param good 이 점수 이상이면 "잘 맞아요"
	 * @param minAvailableWeight 정보가 있는 항목의 가중치 합이 이보다 작으면 점수로 판정하지 않는다
	 * @param preferredOne 선호 성분이 1개 들어 있을 때 점수 (2개 이상 100)
	 * @param priceTolerance 예산을 이 비율 이내로 벗어나면 priceNear 점수
	 * @param reviewMinSamples 분석 리뷰가 이보다 적으면 리뷰 가중치를 줄이고 "참고용"으로 표시
	 */
	public record Thresholds(double good, double minAvailableWeight, double preferredOne, double priceTolerance,
			double priceNear, int reviewMinSamples, double reviewSmallSampleFactor) {
	}
}
