package com.aibeauty.api.review.application;

/**
 * 리뷰 파일 등록으로 새 리뷰가 저장됨. 커밋 뒤에 분석 실행을 요청하는 데 쓴다.
 *
 * @param newReviews 새로 등록한 리뷰 수 (1 이상)
 */
public record ReviewsImportedEvent(long sourceId, int newReviews) {
}
