package com.aibeauty.api.bookmark.api.dto;

import java.time.Instant;

import com.aibeauty.api.bookmark.application.BookmarkService;

/**
 * 남아 있는 북마크 (FR-SHR-01).
 *
 * @param createdAt 처음 북마크한 시각 (다시 추가해도 그대로)
 */
public record ResBookmarkDTO(long productId, Instant createdAt) {

	public static ResBookmarkDTO from(BookmarkService.Bookmark bookmark) {
		return new ResBookmarkDTO(bookmark.productId(), bookmark.createdAt());
	}
}
