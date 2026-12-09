package com.aibeauty.api.review.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.global.api.ResPageDTO;
import com.aibeauty.api.product.domain.SkinType;
import com.aibeauty.api.review.api.dto.ResReviewDTO;
import com.aibeauty.api.review.api.dto.ResReviewSummaryDTO;
import com.aibeauty.api.review.application.ReviewQueryService;
import com.aibeauty.api.review.application.ReviewSummaryQueryService;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** 상품 리뷰 목록 (FR-REV-01, 08)과 세 줄 요약 (FR-REV-03, 04, 05). 비회원도 볼 수 있다 */
@RestController
public class ReviewController {

	static final int MAX_PAGE_SIZE = 50;

	private final ReviewQueryService reviewQueryService;
	private final ReviewSummaryQueryService reviewSummaryQueryService;

	public ReviewController(ReviewQueryService reviewQueryService,
			ReviewSummaryQueryService reviewSummaryQueryService) {
		this.reviewQueryService = reviewQueryService;
		this.reviewSummaryQueryService = reviewSummaryQueryService;
	}

	/** 최신순. skinType(DRY|OILY|COMBINATION|NORMAL)을 주면 그 피부 타입을 밝힌 리뷰만 */
	@GetMapping("/api/products/{productId}/reviews")
	public ResPageDTO<ResReviewDTO> reviews(@PathVariable long productId,
			@RequestParam(required = false) SkinType skinType,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(MAX_PAGE_SIZE) int size) {
		return reviewQueryService.latest(productId, skinType, page, size);
	}

	/** 현재 요약. 요약이 없어도 200이고 status로 까닭(리뷰 부족·요약 전·분석 불가)을 알린다 */
	@GetMapping("/api/products/{productId}/reviews/summary")
	public ResReviewSummaryDTO summary(@PathVariable long productId) {
		return reviewSummaryQueryService.get(productId);
	}
}
