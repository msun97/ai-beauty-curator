package com.aibeauty.api.review.api.dto;

/**
 * 실패한 리뷰 재분석 요청 결과 (FR-ADM-07). 분석은 따로 돌고, 결과는 분석 상태 조회로 확인한다.
 *
 * @param requeued 분석 대기로 돌린 리뷰 수
 */
public record ResReviewAnalysisRetryDTO(int requeued) {
}
