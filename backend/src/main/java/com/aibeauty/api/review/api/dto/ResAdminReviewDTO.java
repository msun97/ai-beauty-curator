package com.aibeauty.api.review.api.dto;

import java.time.LocalDate;

import com.aibeauty.api.review.application.ReviewAdminService.AdminReview;

/** 관리자 리뷰 목록 한 건 (FR-ADM-05) */
public record ResAdminReviewDTO(long id, long productId, String brandName, String productName, String sourceName,
		String content, Short rating, String reviewerSkinType, LocalDate writtenAt, String analysisStatus,
		boolean hidden) {

	public static ResAdminReviewDTO from(AdminReview review) {
		return new ResAdminReviewDTO(review.id(), review.productId(), review.brandName(), review.productName(),
				review.sourceName(), review.content(), review.rating(), review.reviewerSkinType(), review.writtenAt(),
				review.analysisStatus(), review.hidden());
	}
}
