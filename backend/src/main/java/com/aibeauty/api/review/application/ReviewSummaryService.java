package com.aibeauty.api.review.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.aibeauty.api.global.ai.AiGateway;
import com.aibeauty.api.global.ai.LlmClient.LlmRequest;
import com.aibeauty.api.global.ai.LlmClient.LlmResponse;
import com.aibeauty.api.global.ai.LlmException;
import com.aibeauty.api.global.ai.RetryBackoff;
import com.aibeauty.api.review.analysis.ReviewAnalysisResult.TopicMention;
import com.aibeauty.api.review.analysis.ReviewPrompt;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.SummaryInput;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.SummaryRequest;
import com.aibeauty.api.review.analysis.ReviewResponseSchemas;
import com.aibeauty.api.review.analysis.ReviewResponseValidator;
import com.aibeauty.api.review.analysis.ReviewResponseValidator.SummaryValidation;
import com.aibeauty.api.review.analysis.ReviewTopic;
import com.aibeauty.api.review.analysis.Sentiment;
import com.aibeauty.api.review.application.ReviewAnalysisStore.AnalyzedMention;
import com.aibeauty.api.review.application.ReviewAnalysisStore.SummaryScope;

/**
 * 상품 리뷰 세 줄 요약을 만든다 (FR-REV-03, 04, 05). 최근 분석 리뷰(근거 문장이 있는 것) 최대 100건의 근거 문장을 넣는다.
 * <p>
 * 성공하면 새 요약이 현재 요약이 되고, 끝내 실패하면 실패 기록만 남기고 기존 요약을 그대로 둔다.
 * 일시적 오류 뒤에는 {@link RetryBackoff}만큼 기다렸다가 다시 보낸다. 응답 없이 AI 서비스 쪽 오류만 이어졌으면 장애로 보고 실패 기록을 남기지
 * 않는다 (UNAVAILABLE). 실패 기록이 남으면 새 리뷰가 분석될 때까지 다시 시도하지 않기 때문이다.
 */
@Service
public class ReviewSummaryService {

	private static final Logger log = LoggerFactory.getLogger(ReviewSummaryService.class);

	private final ReviewAnalysisStore store;
	private final AiGateway gateway;
	private final RetryBackoff backoff;
	private final Clock clock;

	public ReviewSummaryService(ReviewAnalysisStore store, AiGateway gateway, RetryBackoff backoff, Clock clock) {
		this.store = store;
		this.gateway = gateway;
		this.backoff = backoff;
		this.clock = clock;
	}

	public enum Status {
		/** 새 요약을 저장함 */
		CREATED,
		/** 근거 문장이 있는 분석 리뷰가 3건보다 적어 AI를 부르지 않음 */
		NOT_ENOUGH_REVIEWS,
		/** 끝내 실패함 (기존 요약 유지) */
		FAILED,
		/** AI를 쓸 수 없는 상태라 시도하지 못함 (꺼짐, 비용 상한, 인증 실패, 서비스 장애). 실패 기록을 남기지 않는다 */
		UNAVAILABLE
	}

	/** @param failure 실패 사유 (CREATED·NOT_ENOUGH_REVIEWS면 null) */
	public record Outcome(Status status, int reviewCount, String failure) {
	}

	public Outcome summarize(long productId) {
		List<AnalyzedMention> mentions = store.findMentionsForSummary(productId, ReviewPrompt.ANALYSIS.version(),
				ReviewPromptBuilder.MAX_SUMMARY_REVIEWS);
		Map<Long, List<AnalyzedMention>> byReview = new LinkedHashMap<>();
		mentions.forEach(m -> byReview.computeIfAbsent(m.reviewId(), id -> new ArrayList<>()).add(m));
		if (byReview.size() < ReviewPromptBuilder.MIN_SUMMARY_REVIEWS) {
			return new Outcome(Status.NOT_ENOUGH_REVIEWS, byReview.size(), null);
		}

		List<SummaryInput> inputs = byReview.entrySet()
			.stream()
			.map(e -> new SummaryInput(e.getKey(),
					e.getValue()
						.stream()
						.map(m -> new TopicMention(ReviewTopic.valueOf(m.topic()), Sentiment.valueOf(m.sentiment()),
								m.evidence()))
						.toList()))
			.toList();
		SummaryRequest request = ReviewPromptBuilder.summary(inputs);
		int reviewCount = request.sentSentences().size();
		List<LocalDate> dates = mentions.stream().map(AnalyzedMention::writtenAt).filter(Objects::nonNull).toList();
		LocalDate periodStart = dates.stream().min(Comparator.naturalOrder()).orElse(null);
		LocalDate periodEnd = dates.stream().max(Comparator.naturalOrder()).orElse(null);
		String version = ReviewPrompt.SUMMARY.version();

		String failure = "요약 실패";
		boolean outage = true;
		for (int attempt = 1; attempt <= gateway.maxAttempts(); attempt++) {
			LlmResponse response;
			try {
				response = gateway.call(AiGateway.JobType.SUMMARY, new LlmRequest(request.messages().system(),
						request.messages().user(), ReviewResponseSchemas.summary()));
			}
			catch (LlmException e) {
				failure = e.getMessage();
				outage &= e.serviceError();
				if (e.unavailable()) {
					return new Outcome(Status.UNAVAILABLE, reviewCount, failure);
				}
				if (!e.retryable()) {
					break;
				}
				if (attempt < gateway.maxAttempts()) {
					try {
						backoff.pause(attempt, e.retryAfter());
					}
					catch (LlmException interrupted) {
						return new Outcome(Status.UNAVAILABLE, reviewCount, interrupted.getMessage());
					}
				}
				continue;
			}
			outage = false;
			SummaryValidation validation = ReviewResponseValidator.validateSummary(response.text(), request);
			if (validation.result().isPresent()) {
				store.saveSummary(new SummaryScope(productId, reviewCount, periodStart, periodEnd, version,
						response.model(), clock.instant()), validation.result().get());
				return new Outcome(Status.CREATED, reviewCount, null);
			}
			failure = validation.failure();
		}

		if (outage) {
			log.warn("AI API 장애로 보여 리뷰 요약을 멈춤: productId={}, reason={}", productId, failure);
			return new Outcome(Status.UNAVAILABLE, reviewCount, "AI API 장애로 보여 멈춤 (" + failure + ")");
		}
		store.saveFailedSummary(new SummaryScope(productId, reviewCount, periodStart, periodEnd, version,
				gateway.configuredModel(), clock.instant()));
		log.warn("리뷰 요약 실패: productId={}, reason={}", productId, failure);
		return new Outcome(Status.FAILED, reviewCount, failure);
	}
}
