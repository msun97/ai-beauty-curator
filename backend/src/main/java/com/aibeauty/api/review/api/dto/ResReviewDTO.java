package com.aibeauty.api.review.api.dto;

import java.time.LocalDate;

import com.aibeauty.api.product.domain.SkinType;
import com.aibeauty.api.review.domain.Review;

/**
 * 리뷰 한 건 (FR-REV-01). 출처를 함께 보여준다.
 *
 * @param skinType 작성자가 밝힌 피부 타입 (없으면 null)
 * @param writtenAt 작성일 (없으면 null)
 */
public record ResReviewDTO(long id, String content, Integer rating, SkinTypeDTO skinType, LocalDate writtenAt,
		SourceDTO source) {

	public record SkinTypeDTO(String code, String name) {
	}

	public record SourceDTO(String name, String url) {
	}

	public static ResReviewDTO from(Review review) {
		SkinType skinType = review.getReviewerSkinType();
		return new ResReviewDTO(review.getId(), review.getContent(),
				review.getRating() == null ? null : review.getRating().intValue(),
				skinType == null ? null : new SkinTypeDTO(skinType.name(), skinType.label()), review.getWrittenAt(),
				new SourceDTO(review.getDataSource().getName(), review.getDataSource().getUrl()));
	}
}
