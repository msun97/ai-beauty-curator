package com.aibeauty.api.review.api.dto;

import java.time.Instant;

import com.aibeauty.api.review.application.ReviewAnalysisRunner.RunResult;
import com.aibeauty.api.review.application.ReviewAnalysisStore.StatusCounts;

/**
 * 리뷰 분석 상태 (FR-ADM-07). 실행 요청(202) 뒤에 이 응답으로 진행과 결과를 확인한다.
 *
 * @param running 지금 분석이 실행 중인지
 * @param reviews 분석 상태별 리뷰 수 (전체)
 * @param lastRun 마지막 실행 결과. 서버를 다시 켠 뒤 아직 실행하지 않았으면 null
 */
public record ResReviewAnalysisStatusDTO(boolean running, ReviewCountsDTO reviews, LastRunDTO lastRun) {

	public record ReviewCountsDTO(long pending, long done, long failed, long excluded) {
	}

	/**
	 * @param stopReason 멈춘 사유 (끝까지 처리했으면 null)
	 */
	public record LastRunDTO(Instant startedAt, Instant finishedAt, int batches, int done, int failed, int excluded,
			int pending, String stopReason, int summariesCreated, int summariesFailed) {
	}

	public static ResReviewAnalysisStatusDTO of(boolean running, StatusCounts counts, RunResult lastRun) {
		return new ResReviewAnalysisStatusDTO(running,
				new ReviewCountsDTO(counts.pending(), counts.done(), counts.failed(), counts.excluded()),
				lastRun == null ? null
						: new LastRunDTO(lastRun.startedAt(), lastRun.finishedAt(), lastRun.batches(), lastRun.done(),
								lastRun.failed(), lastRun.excluded(), lastRun.pending(), lastRun.stopReason(),
								lastRun.summariesCreated(), lastRun.summariesFailed()));
	}
}
