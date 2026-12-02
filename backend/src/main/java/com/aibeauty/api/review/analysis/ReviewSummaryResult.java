package com.aibeauty.api.review.analysis;

import java.util.List;

/**
 * 상품 리뷰 세 줄 요약 (FR-REV-03). 응답 검사를 통과한 것만 만들어진다 (NFR-AI-01).
 *
 * @param lines 요약 문장 3개, 순서대로
 */
public record ReviewSummaryResult(List<Line> lines) {

	public ReviewSummaryResult {
		lines = List.copyOf(lines);
	}

	/** @param evidences 이 문장의 근거가 된 원문 문장 (1개 이상) */
	public record Line(String text, List<Evidence> evidences) {

		public Line {
			evidences = List.copyOf(evidences);
		}
	}

	/** @param sentence 요약 입력으로 보낸 그 리뷰의 근거 문장 중 하나 */
	public record Evidence(long reviewId, String sentence) {
	}
}
