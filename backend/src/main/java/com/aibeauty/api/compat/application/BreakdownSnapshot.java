package com.aibeauty.api.compat.application;

import java.util.List;

import com.aibeauty.api.compat.domain.CompatResult;
import com.aibeauty.api.compat.domain.Factor;

/**
 * 추천 상품 하나의 근거 (recommendation_items.score_breakdown, FR-REC-02·07).
 * 핵심 이유 한 줄, 항목별 점수·가중치·근거 문구, 안내를 저장해 나중에 그대로 다시 보여준다.
 */
public record BreakdownSnapshot(
		int schemaVersion,
		String reason,
		List<FactorEntry> factors,
		List<String> notices) {

	public static final int CURRENT_VERSION = 1;

	public record FactorEntry(Factor factor, boolean available, double score, double weight, String message) {
	}

	public static BreakdownSnapshot from(CompatResult result) {
		return new BreakdownSnapshot(CURRENT_VERSION, result.reason(),
				result.factors().stream()
					.map(f -> new FactorEntry(f.factor(), f.available(), f.score(), f.weight(), f.message()))
					.toList(),
				result.notices());
	}
}
