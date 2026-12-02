package com.aibeauty.api.review.application;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.global.api.ResPageDTO;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.product.domain.Product;
import com.aibeauty.api.product.domain.ProductRepository;
import com.aibeauty.api.product.domain.SkinType;
import com.aibeauty.api.review.api.dto.ResReviewDTO;
import com.aibeauty.api.review.domain.Review;
import com.aibeauty.api.review.domain.ReviewRepository;

/** 상품 리뷰 목록 (FR-REV-01, 08). 숨김 상품은 상품 상세처럼 없는 상품으로 본다 */
@Service
public class ReviewQueryService {

	private final ReviewRepository reviewRepository;
	private final ProductRepository productRepository;

	public ReviewQueryService(ReviewRepository reviewRepository, ProductRepository productRepository) {
		this.reviewRepository = reviewRepository;
		this.productRepository = productRepository;
	}

	@Transactional(readOnly = true)
	public ResPageDTO<ResReviewDTO> latest(long productId, SkinType skinType, int page, int size) {
		productRepository.findById(productId)
			.filter(Product::isVisible)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "productId=" + productId));
		Slice<Review> slice = reviewRepository.findLatest(productId, skinType, PageRequest.of(page, size));
		return new ResPageDTO<>(slice.getContent().stream().map(ResReviewDTO::from).toList(), page, size,
				slice.hasNext());
	}
}
