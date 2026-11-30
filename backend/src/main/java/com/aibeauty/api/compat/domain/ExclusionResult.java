package com.aibeauty.api.compat.domain;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 제외 정책을 적용한 결과.
 *
 * @param candidates 점수로 줄 세울 남은 후보 (넘겨받은 순서 유지)
 * @param counts 이유별 제외 수 (모든 이유가 들어 있고, 없으면 0)
 */
public record ExclusionResult(List<ProductFacts> candidates, Map<ExclusionReason, Integer> counts) {

	public ExclusionResult {
		candidates = List.copyOf(candidates);
		EnumMap<ExclusionReason, Integer> all = new EnumMap<>(ExclusionReason.class);
		for (ExclusionReason reason : ExclusionReason.values()) {
			all.put(reason, counts.getOrDefault(reason, 0));
		}
		counts = Collections.unmodifiableMap(all);
	}

	public int excludedCount() {
		return counts.values().stream().mapToInt(Integer::intValue).sum();
	}

	/** 화면 안내 문구 (FR-REC-04). 0개인 이유는 빼고 판정 순서대로 */
	public List<String> messages() {
		return Arrays.stream(ExclusionReason.values())
			.filter(reason -> counts.get(reason) > 0)
			.map(reason -> reason.message(counts.get(reason)))
			.toList();
	}
}
