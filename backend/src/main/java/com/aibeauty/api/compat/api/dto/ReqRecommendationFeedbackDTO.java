package com.aibeauty.api.compat.api.dto;

import com.aibeauty.api.compat.domain.FeedbackType;

import jakarta.validation.constraints.NotNull;

/**
 * 추천 피드백 남기기 (FR-REC-06).
 *
 * @param feedback INTERESTED | NOT_INTERESTED
 * @param recommendationId 피드백을 누른 추천 결과의 ID (생략 가능, 본인 추천에 이 상품이 있을 때만 그 항목에 연결)
 */
public record ReqRecommendationFeedbackDTO(
		@NotNull(message = "관심 있어요 또는 관심 없어요를 골라 주세요.") FeedbackType feedback,
		Long recommendationId) {
}
