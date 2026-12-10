package com.aibeauty.api.product.api.dto;

import java.time.Instant;
import java.util.List;

import com.aibeauty.api.product.application.ProductAdminService.Detail;
import com.aibeauty.api.product.application.ProductAdminService.IngredientLine;
import com.aibeauty.api.product.domain.SkinType;

/** 관리자 상품 상세 (수정 화면). 전성분 줄마다 표준 성분 매칭 여부를 함께 준다 */
public record ResAdminProductDTO(long id, String brand, String name, String categoryCode, String description,
		String imageUrl, String volume, Integer price, List<IngredientDTO> ingredients, List<SkinType> skinTypes,
		List<String> concernCodes, String sourceUrl, String status, Instant updatedAt) {

	/** @param standardName 매칭된 표준 성분명 (매칭 안 되면 null) */
	public record IngredientDTO(String rawName, Long ingredientId, String standardName) {

		static IngredientDTO from(IngredientLine line) {
			return new IngredientDTO(line.rawName(), line.ingredientId(), line.standardName());
		}
	}

	public static ResAdminProductDTO from(Detail detail) {
		return new ResAdminProductDTO(detail.id(), detail.brand(), detail.name(), detail.categoryCode(),
				detail.description(), detail.imageUrl(), detail.volume(), detail.price(),
				detail.ingredients().stream().map(IngredientDTO::from).toList(), detail.skinTypes(),
				detail.concernCodes(), detail.sourceUrl(), detail.status(), detail.updatedAt());
	}
}
