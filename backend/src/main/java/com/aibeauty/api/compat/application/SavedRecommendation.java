package com.aibeauty.api.compat.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.aibeauty.api.compat.domain.Badge;
import com.aibeauty.api.compat.domain.ExclusionReason;
import com.aibeauty.api.compat.domain.ExclusionResult;

/**
 * 저장된 추천 결과 (다시 보여주기·재현 확인용).
 *
 * @param categoryId 카테고리별 추천이면 그 카테고리, 전체면 null
 * @param exclusion 이유별 제외 수 (모든 이유가 들어 있고, 없으면 0)
 * @param items 순위 순서
 */
public record SavedRecommendation(
		long id,
		long ruleVersionId,
		String ruleVersion,
		Long categoryId,
		Instant createdAt,
		ProfileSnapshot profile,
		Map<ExclusionReason, Integer> exclusion,
		List<Item> items) {

	public SavedRecommendation {
		items = List.copyOf(items);
	}

	/** 저장 당시와 같은 제외 안내 문구 (FR-REC-04) */
	public List<String> exclusionMessages() {
		return new ExclusionResult(List.of(), exclusion).messages();
	}

	public record Item(int rank, long productId, double totalScore, Badge badge, BreakdownSnapshot breakdown) {
	}
}
