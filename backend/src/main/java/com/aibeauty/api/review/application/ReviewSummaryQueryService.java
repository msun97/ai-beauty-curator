package com.aibeauty.api.review.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.product.domain.Product;
import com.aibeauty.api.product.domain.ProductRepository;
import com.aibeauty.api.review.analysis.ReviewPrompt;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder;
import com.aibeauty.api.review.api.dto.ResReviewSummaryDTO;
import com.aibeauty.api.review.api.dto.ResReviewSummaryDTO.Status;

/**
 * 상품 리뷰 세 줄 요약 조회 (FR-REV-03, 04, 05). 저장된 요약만 읽고 AI는 부르지 않는다.
 * 숨김 상품은 상품 상세처럼 없는 상품으로 본다.
 * <ol>
 * <li>현재 요약이 있으면 READY (마지막 시도가 실패했어도 기존 요약)</li>
 * <li>요약 실패 기록만 있으면 UNAVAILABLE</li>
 * <li>요약에 쓸 수 있는 분석 리뷰가 3건보다 적으면 NOT_ENOUGH_REVIEWS</li>
 * <li>그 밖에는 PENDING</li>
 * </ol>
 */
@Service
public class ReviewSummaryQueryService {

	private final ReviewSummaryReader reader;
	private final ProductRepository productRepository;

	public ReviewSummaryQueryService(ReviewSummaryReader reader, ProductRepository productRepository) {
		this.reader = reader;
		this.productRepository = productRepository;
	}

	@Transactional(readOnly = true)
	public ResReviewSummaryDTO get(long productId) {
		productRepository.findById(productId)
			.filter(Product::isVisible)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "productId=" + productId));
		return reader.findCurrent(productId).orElseGet(() -> ResReviewSummaryDTO.empty(statusWithoutSummary(productId)));
	}

	private Status statusWithoutSummary(long productId) {
		if (reader.hasFailedAttempt(productId)) {
			return Status.UNAVAILABLE;
		}
		int summarizable = reader.countSummarizableReviews(productId, ReviewPrompt.ANALYSIS.version());
		return summarizable < ReviewPromptBuilder.MIN_SUMMARY_REVIEWS ? Status.NOT_ENOUGH_REVIEWS : Status.PENDING;
	}
}
