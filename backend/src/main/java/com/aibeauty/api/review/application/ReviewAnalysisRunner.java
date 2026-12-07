package com.aibeauty.api.review.application;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;

import com.aibeauty.api.global.ai.AiAsyncConfig;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.review.analysis.ReviewPrompt;
import com.aibeauty.api.review.application.ReviewAnalysisService.BatchResult;
import com.aibeauty.api.review.application.ReviewSummaryService.Outcome;
import com.aibeauty.api.review.application.ReviewSummaryService.Status;
import com.aibeauty.api.review.domain.ReviewErrorCode;

/**
 * 리뷰 분석 실행 한 번: 대기 리뷰를 묶음으로 끝까지 분석한 뒤, 새로 분석된 리뷰가 있는 상품의 주제별 경향 집계(FR-CMP-02)를 다시 세고
 * 세 줄 요약을 만든다 (FR-REV-02~05). 집계는 AI를 부르지 않아 AI를 쓸 수 없게 되어 멈춘 실행에서도 한다.
 * <p>
 * 실행은 AI 전용 스레드({@link AiAsyncConfig#AI_EXECUTOR})에서 하고, 한 번에 하나만 돈다. 이미 돌고 있으면 새 요청은 바로 돌려보낸다.
 * 서버가 1대라 프로세스 안의 잠금으로 충분하다 (여러 대가 되면 DB 잠금으로 바꾼다).
 * <p>
 * AI를 쓸 수 없는 상태(꺼짐, 비용 상한, 인증 실패)면 그 자리에서 멈춘다. 남은 리뷰는 대기로 남아 다음 실행에서 처리된다.
 */
@Component
public class ReviewAnalysisRunner {

	private static final Logger log = LoggerFactory.getLogger(ReviewAnalysisRunner.class);

	private final ReviewAnalysisService analysisService;
	private final ReviewSummaryService summaryService;
	private final ReviewAnalysisStore store;
	private final Executor executor;
	private final Clock clock;
	private final int maxBatchesPerRun;
	private final AtomicBoolean running = new AtomicBoolean(false);
	/** 마지막 실행 결과. 메모리에만 두므로 서버를 다시 켜면 비어 있다 (리뷰별 결과·비용은 DB에 남는다) */
	private final AtomicReference<RunResult> lastRun = new AtomicReference<>();

	public ReviewAnalysisRunner(ReviewAnalysisService analysisService, ReviewSummaryService summaryService,
			ReviewAnalysisStore store, @Qualifier(AiAsyncConfig.AI_EXECUTOR) Executor executor, Clock clock,
			@Value("${app.ai.analysis.max-batches-per-run:50}") int maxBatchesPerRun) {
		this.analysisService = analysisService;
		this.summaryService = summaryService;
		this.store = store;
		this.executor = executor;
		this.clock = clock;
		this.maxBatchesPerRun = Math.max(1, maxBatchesPerRun);
	}

	/**
	 * 실행 한 번의 결과.
	 *
	 * @param batches 처리한 분석 묶음 수
	 * @param stopReason 멈춘 사유 (끝까지 처리했으면 null)
	 * @param summariesCreated 새로 만든 요약 수
	 * @param summariesFailed 끝내 실패한 요약 수 (기존 요약 유지)
	 */
	public record RunResult(Instant startedAt, Instant finishedAt, int batches, int done, int failed, int excluded,
			int pending, String stopReason, int summariesCreated, int summariesFailed) {
	}

	/**
	 * 재분석 요청 결과.
	 *
	 * @param reviewsRequeued 분석 대기로 돌린 리뷰 수
	 * @param summariesRequeued 이번 실행에서 요약을 다시 시도할 상품 수 (마지막 요약 시도가 실패한 상품)
	 */
	public record RetryResult(int reviewsRequeued, int summariesRequeued) {
	}

	/** 실행을 요청한다. 이미 돌고 있거나 AI 작업 스레드가 받지 않으면 false (요청이 무시됨) */
	public boolean trigger() {
		return running.compareAndSet(false, true) && submit(List.of());
	}

	/** 관리자 실행 요청. 이미 돌고 있으면 거절한다 (FR-ADM-07) */
	public void start() {
		if (!trigger()) {
			throw new BusinessException(ReviewErrorCode.ANALYSIS_ALREADY_RUNNING);
		}
	}

	/**
	 * 분석에 실패한 리뷰를 모두 대기로 돌리고 실행을 요청한다 (FR-ADM-07). 성공하면 실패 기록은 성공으로 덮인다.
	 * 마지막 요약 시도가 실패한 상품도 이번 실행에서 요약을 다시 시도한다 (주기 실행은 새 리뷰가 분석될 때까지 다시 시도하지 않는다).
	 * 실행 중에 대기로 돌리면 진행 중인 실행이 함께 가져갈 수 있어, 실행 중이면 아무것도 바꾸지 않고 거절한다.
	 */
	public RetryResult retryFailed() {
		if (!running.compareAndSet(false, true)) {
			throw new BusinessException(ReviewErrorCode.ANALYSIS_ALREADY_RUNNING);
		}
		int requeued;
		List<Long> failedSummaries;
		try {
			requeued = store.requeueFailed();
			failedSummaries = store.findProductsWithFailedSummary(ReviewPrompt.SUMMARY.version());
		}
		catch (RuntimeException e) {
			running.set(false);
			throw e;
		}
		submit(failedSummaries);
		return new RetryResult(requeued, failedSummaries.size());
	}

	/**
	 * 실행 중 표시를 잡은 뒤에 부른다. 거절되면 표시를 되돌린다 (대기 리뷰는 다음 실행에서 처리)
	 *
	 * @param retrySummaries 새 분석 리뷰가 없어도 요약을 다시 시도할 상품
	 */
	private boolean submit(List<Long> retrySummaries) {
		try {
			executor.execute(() -> runGuarded(retrySummaries));
			return true;
		}
		catch (TaskRejectedException e) {
			log.warn("AI 작업 스레드가 받지 않아 이번 분석 실행을 건너뜁니다");
			running.set(false);
			return false;
		}
	}

	public boolean isRunning() {
		return running.get();
	}

	public Optional<RunResult> lastRun() {
		return Optional.ofNullable(lastRun.get());
	}

	public ReviewAnalysisStore.StatusCounts reviewCounts() {
		return store.countByStatus();
	}

	private void runGuarded(List<Long> retrySummaries) {
		try {
			run(retrySummaries);
		}
		catch (RuntimeException e) {
			// DB 장애 등. 처리하지 못한 리뷰는 대기로 남으므로 다음 실행에서 다시 시도한다
			log.error("리뷰 분석 실행 중 오류", e);
		}
		finally {
			running.set(false);
		}
	}

	RunResult run() {
		return run(List.of());
	}

	RunResult run(List<Long> retrySummaries) {
		Instant startedAt = clock.instant();
		int batches = 0;
		int done = 0;
		int failed = 0;
		int excluded = 0;
		int pending = 0;
		String stopReason = null;
		boolean unavailable = false;

		while (batches < maxBatchesPerRun) {
			BatchResult batch = analysisService.analyzeNextBatch();
			if (batch.requested() == 0) {
				break;
			}
			batches++;
			done += batch.done();
			failed += batch.failed();
			excluded += batch.excluded();
			pending += batch.pending();
			if (batch.unavailable()) {
				stopReason = batch.stopReason();
				unavailable = true;
				break;
			}
		}
		if (batches == maxBatchesPerRun && stopReason == null) {
			stopReason = "한 번에 처리할 묶음 수(" + maxBatchesPerRun + ")에 도달함. 남은 리뷰는 다음 실행에서 처리";
		}

		refreshReviewStats();

		int created = 0;
		int summaryFailed = 0;
		if (!unavailable) {
			LinkedHashSet<Long> productIds = new LinkedHashSet<>(store
				.findProductsNeedingSummary(ReviewPrompt.ANALYSIS.version(), ReviewPrompt.SUMMARY.version()));
			productIds.addAll(retrySummaries);
			for (long productId : productIds) {
				Outcome outcome = summaryService.summarize(productId);
				if (outcome.status() == Status.UNAVAILABLE) {
					stopReason = outcome.failure();
					break;
				}
				if (outcome.status() == Status.CREATED) {
					created++;
				}
				else if (outcome.status() == Status.FAILED) {
					summaryFailed++;
				}
			}
		}

		RunResult result = new RunResult(startedAt, clock.instant(), batches, done, failed, excluded, pending,
				stopReason, created, summaryFailed);
		lastRun.set(result);
		log.info("리뷰 분석 실행 완료: {}", result);
		return result;
	}

	/** 이번 실행까지 분석된 리뷰로 주제별 경향 집계를 다시 센다. 한 상품이 실패해도 나머지는 센다 */
	private void refreshReviewStats() {
		String version = ReviewPrompt.ANALYSIS.version();
		for (long productId : store.findProductsNeedingStats(version)) {
			try {
				store.refreshReviewStats(productId, version, clock.instant());
			}
			catch (RuntimeException e) {
				log.error("리뷰 주제별 집계 실패: productId={}", productId, e);
			}
		}
	}
}
