package com.aibeauty.api.compat.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.compat.api.dto.ReqRecommendationFeedbackDTO;
import com.aibeauty.api.compat.api.dto.ResRecommendationFeedbackDTO;
import com.aibeauty.api.compat.api.dto.ResRecommendationFeedbackProductDTO;
import com.aibeauty.api.compat.application.RecommendationFeedbackService;
import com.aibeauty.api.compat.domain.FeedbackType;
import com.aibeauty.api.global.api.ResPageDTO;
import com.aibeauty.api.product.api.ProductController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 추천 피드백 "관심 있어요 / 관심 없어요" (FR-REC-06). 본인 것만 다룬다 (경로에 회원 ID 없음).
 * 피부 정보가 아니라 동의를 철회해도 쓸 수 있다 (docs/scoring.md 7장 피드백).
 */
@RestController
@RequestMapping("/api/users/me/recommendation-feedbacks")
public class RecommendationFeedbackController {

	private final RecommendationFeedbackService feedbackService;

	public RecommendationFeedbackController(RecommendationFeedbackService feedbackService) {
		this.feedbackService = feedbackService;
	}

	/** 최근 것부터. feedback을 빼면 둘 다 */
	@GetMapping
	public ResPageDTO<ResRecommendationFeedbackProductDTO> list(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) FeedbackType feedback,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(ProductController.MAX_PAGE_SIZE) int size) {
		return feedbackService.list(userId(jwt), feedback, page, size).map(ResRecommendationFeedbackProductDTO::from);
	}

	/** 남기기·바꾸기. 없거나 숨긴 상품이면 404 */
	@PutMapping("/{productId}")
	public ResRecommendationFeedbackDTO give(@AuthenticationPrincipal Jwt jwt, @PathVariable long productId,
			@Valid @RequestBody ReqRecommendationFeedbackDTO request) {
		return ResRecommendationFeedbackDTO
			.from(feedbackService.give(userId(jwt), productId, request.feedback(), request.recommendationItemId()));
	}

	/** 취소 ("관심 없어요" 되돌리기). 없어도 204 */
	@DeleteMapping("/{productId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable long productId) {
		feedbackService.cancel(userId(jwt), productId);
	}

	private static long userId(Jwt jwt) {
		return Long.parseLong(jwt.getSubject());
	}
}
