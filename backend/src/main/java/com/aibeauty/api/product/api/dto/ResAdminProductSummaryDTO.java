package com.aibeauty.api.product.api.dto;

import java.time.Instant;

import com.aibeauty.api.product.application.ProductAdminService.Summary;

/** 관리자 상품 목록 한 줄. matchedCount < ingredientCount면 매칭 안 된 성분이 있다 */
public record ResAdminProductSummaryDTO(long id, String brand, String name, String categoryName, Integer price,
		String status, String imageUrl, int ingredientCount, int matchedCount, Instant updatedAt) {

	public static ResAdminProductSummaryDTO from(Summary summary) {
		return new ResAdminProductSummaryDTO(summary.id(), summary.brand(), summary.name(), summary.categoryName(),
				summary.price(), summary.status(), summary.imageUrl(), summary.ingredientCount(),
				summary.matchedCount(), summary.updatedAt());
	}
}
