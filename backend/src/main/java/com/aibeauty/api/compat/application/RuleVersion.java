package com.aibeauty.api.compat.application;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 관리 화면에서 보는 규칙 버전 한 개. 가중치·기준값은 저장된 값을 그대로 담는다.
 * 계산 방식이 바뀌어 버전마다 항목이 다를 수 있고, 관리 화면은 어떤 버전이든 열 수 있어야 하기 때문이다
 * (계산용 형식은 ScoringRule - ScoringRuleReader).
 *
 * @param createdBy 만든 관리자 ID. 마이그레이션으로 넣은 버전이거나 계정이 삭제됐으면 null
 * @param recommendationCount 이 버전으로 계산된 추천 수 (보관 중인 것만)
 */
public record RuleVersion(long id, String version, Map<String, Object> weights, Map<String, Object> thresholds,
		String changeNote, boolean active, Long createdBy, Instant createdAt, long recommendationCount) {

	/** 비교용으로 펼친 값 (weights.concern, thresholds.good, …) */
	public Map<String, Object> values() {
		Map<String, Object> values = new LinkedHashMap<>();
		weights.forEach((key, value) -> values.put("weights." + key, value));
		thresholds.forEach((key, value) -> values.put("thresholds." + key, value));
		return values;
	}
}
