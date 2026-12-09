package com.aibeauty.api.review.domain;

/**
 * 리뷰 AI 분석 상태 (FR-REV-02, 06). 코드는 DB CHECK 제약(reviews.analysis_status)과 같아야 한다.
 */
public enum ReviewAnalysisStatus {
	/** 등록 직후. 분석 배치가 가져간다 */
	PENDING,
	DONE,
	/** 재시도까지 실패 (FR-REV-05) */
	FAILED,
	/** 개인정보 마스킹이 어려워 분석 대상에서 제외 (FR-REV-06) */
	EXCLUDED
}
