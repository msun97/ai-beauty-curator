package com.aibeauty.api.compat.application;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import com.aibeauty.api.compat.domain.ScoringRule;

/**
 * 관리 화면에서 보는 규칙 버전 한 개.
 *
 * @param createdBy 만든 관리자 ID. 마이그레이션으로 넣은 버전이거나 계정이 삭제됐으면 null
 * @param recommendationCount 이 버전으로 계산된 추천 수 (보관 중인 것만)
 */
public record RuleVersion(long id, String version, ScoringRule.Weights weights, ScoringRule.Thresholds thresholds,
		String changeNote, boolean active, Long createdBy, Instant createdAt, long recommendationCount) {

	/** 비교용으로 펼친 값 (weights.concern, thresholds.good, …) */
	public Map<String, Number> values() {
		Map<String, Number> values = new LinkedHashMap<>();
		values.put("weights.concern", weights.concern());
		values.put("weights.skinType", weights.skinType());
		values.put("weights.preferred", weights.preferred());
		values.put("weights.price", weights.price());
		values.put("weights.review", weights.review());
		values.put("thresholds.good", thresholds.good());
		values.put("thresholds.minAvailableWeight", thresholds.minAvailableWeight());
		values.put("thresholds.preferredOne", thresholds.preferredOne());
		values.put("thresholds.priceTolerance", thresholds.priceTolerance());
		values.put("thresholds.priceNear", thresholds.priceNear());
		values.put("thresholds.reviewMinSamples", thresholds.reviewMinSamples());
		values.put("thresholds.reviewSmallSampleFactor", thresholds.reviewSmallSampleFactor());
		return values;
	}
}
