package com.aibeauty.api.compat.api.dto;

import java.time.Instant;

import com.aibeauty.api.compat.application.RecommendationFeedbackService;

/**
 * 남아 있는 추천 피드백 (FR-REC-06).
 *
 * @param recommendationItemId 연결된 추천 항목. 연결하지 않았거나 그 추천이 지워졌으면 null
 * @param createdAt 지금 피드백을 남긴 시각 (같은 피드백을 다시 남겨도 그대로)
 */
public record ResRecommendationFeedbackDTO(long productId, String feedback, Long recommendationItemId,
		Instant createdAt) {

	public static ResRecommendationFeedbackDTO from(RecommendationFeedbackService.Feedback feedback) {
		return new ResRecommendationFeedbackDTO(feedback.productId(), feedback.feedback().name(),
				feedback.recommendationItemId(), feedback.createdAt());
	}
}
