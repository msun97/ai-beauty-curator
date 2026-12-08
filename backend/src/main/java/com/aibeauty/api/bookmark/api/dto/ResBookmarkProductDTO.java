package com.aibeauty.api.bookmark.api.dto;

import java.time.Instant;

import com.aibeauty.api.bookmark.application.BookmarkService;
import com.aibeauty.api.product.api.dto.ResProductCardDTO;

/** 북마크 목록의 한 줄 (상품 카드 + 저장 시각, FR-SHR-01) */
public record ResBookmarkProductDTO(ResProductCardDTO product, Instant createdAt) {

	public static ResBookmarkProductDTO from(BookmarkService.Listed listed) {
		return new ResBookmarkProductDTO(ResProductCardDTO.from(listed.product()), listed.bookmark().createdAt());
	}
}
