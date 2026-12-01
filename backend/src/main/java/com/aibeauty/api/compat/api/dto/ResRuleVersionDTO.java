package com.aibeauty.api.compat.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.aibeauty.api.compat.application.RuleVersion;
import com.aibeauty.api.compat.application.RuleVersionService;

/**
 * 규칙 버전 상세 (FR-ADM-08). 가중치·기준값 전체(저장된 그대로)와 직전 버전 대비 바뀐 값.
 *
 * @param previousVersion 직전 버전 이름 (가장 먼저 만든 버전이면 null)
 * @param changes 직전 버전 대비 바뀐 값 (예: weights.concern 35 → 40). 한쪽에만 있는 항목이면 다른 쪽은 null
 */
public record ResRuleVersionDTO(
		long id,
		String version,
		boolean active,
		Map<String, Object> weights,
		Map<String, Object> thresholds,
		String changeNote,
		Long createdBy,
		Instant createdAt,
		long recommendationCount,
		String previousVersion,
		List<Change> changes) {

	public record Change(String key, Object before, Object after) {
	}

	public static ResRuleVersionDTO from(RuleVersionService.Detail detail) {
		RuleVersion v = detail.version();
		return new ResRuleVersionDTO(v.id(), v.version(), v.active(), v.weights(), v.thresholds(), v.changeNote(),
				v.createdBy(), v.createdAt(), v.recommendationCount(),
				detail.previous().map(RuleVersion::version).orElse(null),
				detail.changes().stream().map(c -> new Change(c.key(), c.before(), c.after())).toList());
	}
}
