package com.aibeauty.api.review.api.dto;

import com.aibeauty.api.review.application.ReviewAnalysisRunner;

/**
 * 실패한 리뷰·요약 재분석 요청 결과 (FR-ADM-07). 분석은 따로 돌고, 결과는 분석 상태 조회로 확인한다.
 *
 * @param requeued 분석 대기로 돌린 리뷰 수
 * @param summariesRequeued 요약을 다시 시도할 상품 수 (마지막 요약 시도가 실패한 상품)
 */
public record ResReviewAnalysisRetryDTO(int requeued, int summariesRequeued) {

	public static ResReviewAnalysisRetryDTO of(ReviewAnalysisRunner.RetryResult result) {
		return new ResReviewAnalysisRetryDTO(result.reviewsRequeued(), result.summariesRequeued());
	}
}
