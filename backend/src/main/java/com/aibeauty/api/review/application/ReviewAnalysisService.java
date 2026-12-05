package com.aibeauty.api.review.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.aibeauty.api.global.ai.AiGateway;
import com.aibeauty.api.global.ai.LlmClient.LlmRequest;
import com.aibeauty.api.global.ai.LlmClient.LlmResponse;
import com.aibeauty.api.global.ai.LlmException;
import com.aibeauty.api.review.analysis.ReviewMasker;
import com.aibeauty.api.review.analysis.ReviewPrompt;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.AnalysisRequest;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.ReviewInput;
import com.aibeauty.api.review.analysis.ReviewResponseSchemas;
import com.aibeauty.api.review.analysis.ReviewResponseValidator;
import com.aibeauty.api.review.analysis.ReviewResponseValidator.AnalysisValidation;
import com.aibeauty.api.review.application.ReviewAnalysisStore.PendingReview;

/**
 * 분석 대기 리뷰를 한 묶음(최대 20건) 분석한다 (FR-REV-02, 05, 06, 07). 마스킹 → 프롬프트 → AI 호출 → 응답 검사 → 저장.
 * <p>
 * 일부 리뷰만 검사에 실패하면 그 리뷰만 다시 보낸다. 재시도는 첫 시도를 포함해 {@link AiGateway#maxAttempts()}번까지이고, 다시 해도 소용없는 실패(요청
 * 오류, 거절)는 바로 멈춘다. 끝내 실패한 리뷰는 FAILED로 사유와 함께 남긴다.
 * <p>
 * AI를 쓸 수 없는 상태(꺼짐, 비용 상한, 인증 실패)면 남은 리뷰를 실패로 남기지 않고 대기(PENDING)로 둔다.
 */
@Service
public class ReviewAnalysisService {

	private static final Logger log = LoggerFactory.getLogger(ReviewAnalysisService.class);

	private final ReviewAnalysisStore store;
	private final AiGateway gateway;
	private final Clock clock;

	public ReviewAnalysisService(ReviewAnalysisStore store, AiGateway gateway, Clock clock) {
		this.store = store;
		this.gateway = gateway;
		this.clock = clock;
	}

	/**
	 * @param requested 꺼낸 대기 리뷰 수 (0이면 할 일이 없었음)
	 * @param pending 대기로 남긴 리뷰 수 (AI를 쓸 수 없어 멈춘 경우)
	 * @param stopReason 다시 해도 소용없어 멈춘 사유 (없으면 null). unavailable이면 다음 묶음도 같은 이유로 실패하므로 작업을 멈춘다
	 */
	public record BatchResult(int requested, int done, int failed, int excluded, int pending, String stopReason,
			boolean unavailable) {
	}

	public BatchResult analyzeNextBatch() {
		List<PendingReview> pending = store.findPending(ReviewPromptBuilder.MAX_ANALYSIS_BATCH);
		if (pending.isEmpty()) {
			return new BatchResult(0, 0, 0, 0, 0, null, false);
		}

		List<ReviewInput> remaining = new ArrayList<>();
		List<Long> excluded = new ArrayList<>();
		for (PendingReview review : pending) {
			ReviewMasker.Masked masked = ReviewMasker.mask(review.content());
			if (masked.excluded()) {
				excluded.add(review.id());
			}
			else {
				remaining.add(new ReviewInput(review.id(), masked.text()));
			}
		}
		store.markExcluded(excluded);

		String version = ReviewPrompt.ANALYSIS.version();
		Map<Long, String> lastFailure = new LinkedHashMap<>();
		String stopReason = null;
		boolean unavailable = false;
		int done = 0;
		for (int attempt = 1; attempt <= gateway.maxAttempts() && !remaining.isEmpty(); attempt++) {
			AnalysisRequest request = ReviewPromptBuilder.analysis(remaining);
			LlmResponse response;
			try {
				response = gateway.call(AiGateway.JobType.REVIEW_ANALYSIS, new LlmRequest(request.messages().system(),
						request.messages().user(), ReviewResponseSchemas.analysis()));
			}
			catch (LlmException e) {
				remaining.forEach(input -> lastFailure.put(input.reviewId(), e.getMessage()));
				if (!e.retryable()) {
					stopReason = e.getMessage();
					unavailable = e.unavailable();
					break;
				}
				continue;
			}
			AnalysisValidation validation = ReviewResponseValidator.validateAnalysis(response.text(), request);
			store.saveSuccess(validation.results(), version, response.model(), clock.instant());
			done += validation.results().size();
			lastFailure.putAll(validation.failures());
			Set<Long> failedIds = validation.failures().keySet();
			remaining = remaining.stream().filter(input -> failedIds.contains(input.reviewId())).toList();
		}

		if (unavailable) {
			BatchResult result = new BatchResult(pending.size(), done, 0, excluded.size(), remaining.size(), stopReason,
					true);
			log.warn("AI를 쓸 수 없어 리뷰 분석을 멈춤 (남은 리뷰는 대기): {}", result);
			return result;
		}
		for (ReviewInput input : remaining) {
			store.saveFailure(input.reviewId(), lastFailure.getOrDefault(input.reviewId(), "분석 실패"), version,
					gateway.configuredModel(), clock.instant());
		}
		BatchResult result = new BatchResult(pending.size(), done, remaining.size(), excluded.size(), 0, stopReason,
				false);
		log.info("리뷰 분석 묶음 처리: {}", result);
		return result;
	}
}
