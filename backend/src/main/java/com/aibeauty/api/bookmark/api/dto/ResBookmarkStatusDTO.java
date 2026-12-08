package com.aibeauty.api.bookmark.api.dto;

import java.util.List;

/**
 * 북마크 여부 (FR-SHR-01).
 *
 * @param bookmarkedProductIds 물어본 상품 중 북마크한 상품 (물어본 순서대로). 숨긴 상품은 빠진다
 */
public record ResBookmarkStatusDTO(List<Long> bookmarkedProductIds) {
}
