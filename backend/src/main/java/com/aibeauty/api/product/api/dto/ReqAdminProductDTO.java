package com.aibeauty.api.product.api.dto;

import java.util.List;

import com.aibeauty.api.product.application.ProductAdminService.Command;
import com.aibeauty.api.product.domain.ProductStatus;
import com.aibeauty.api.product.domain.SkinType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * 관리자 상품 등록·수정 (FR-ADM-01).
 *
 * @param ingredients 전성분 원문. 쉼표로 나눈다 (예: "정제수, 글리세린, 나이아신아마이드")
 */
public record ReqAdminProductDTO(
		@NotBlank(message = "브랜드를 입력해 주세요.") @Size(max = 100, message = "브랜드는 100자까지 입력할 수 있어요.") String brand,
		@NotBlank(message = "상품명을 입력해 주세요.") @Size(max = 200, message = "상품명은 200자까지 입력할 수 있어요.") String name,
		@NotBlank(message = "카테고리를 골라 주세요.") String categoryCode,
		@Size(max = 2000, message = "설명은 2000자까지 입력할 수 있어요.") String description,
		@Size(max = 500, message = "이미지 주소는 500자까지 입력할 수 있어요.")
		@Pattern(regexp = "^$|^https?://\\S+$", message = "이미지 주소는 http:// 또는 https://로 시작해야 해요.") String imageUrl,
		@Size(max = 50, message = "용량은 50자까지 입력할 수 있어요.") String volume,
		@PositiveOrZero(message = "가격은 0 이상이어야 해요.") Integer price,
		@Size(max = 20000, message = "전성분이 너무 길어요.") String ingredients,
		List<SkinType> skinTypes,
		List<String> concernCodes,
		@Size(max = 500, message = "출처 주소는 500자까지 입력할 수 있어요.")
		@Pattern(regexp = "^$|^https?://\\S+$", message = "출처 주소는 http:// 또는 https://로 시작해야 해요.") String sourceUrl,
		@NotNull(message = "노출 상태를 골라 주세요.") ProductStatus status) {

	public Command toCommand() {
		return new Command(brand, name, categoryCode, description, imageUrl, volume, price, ingredients,
				skinTypes == null ? List.of() : skinTypes, concernCodes == null ? List.of() : concernCodes, sourceUrl,
				status);
	}
}
