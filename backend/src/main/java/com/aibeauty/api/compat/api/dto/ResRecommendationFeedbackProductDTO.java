package com.aibeauty.api.compat.api.dto;

import java.time.Instant;

import com.aibeauty.api.compat.application.RecommendationFeedbackService;
import com.aibeauty.api.product.api.dto.ResProductCardDTO;

/** 피드백 목록의 한 줄 (상품 카드 + 피드백, FR-REC-06). "관심 없어요" 되돌리기 화면에서 쓴다 */
public record ResRecommendationFeedbackProductDTO(ResProductCardDTO product, String feedback, Instant createdAt) {

	public static ResRecommendationFeedbackProductDTO from(RecommendationFeedbackService.Listed listed) {
		return new ResRecommendationFeedbackProductDTO(ResProductCardDTO.from(listed.product()),
				listed.feedback().feedback().name(), listed.feedback().createdAt());
	}
}
