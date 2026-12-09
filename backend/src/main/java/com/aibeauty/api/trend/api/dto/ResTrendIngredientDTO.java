package com.aibeauty.api.trend.api.dto;

import com.aibeauty.api.trend.query.TrendIngredientRow;

/** 성분 순위 항목 (FR-TRD-05 카드) */
public record ResTrendIngredientDTO(ResTrendRankDTO rank, Ingredient ingredient) {

	/**
	 * @param description 일반적 특성. 없으면 null
	 * @param productCount 이 성분이 들어간 노출 중인 상품 수
	 */
	public record Ingredient(long id, String standardName, String description, long productCount) {
	}

	public static ResTrendIngredientDTO from(TrendIngredientRow row) {
		return new ResTrendIngredientDTO(ResTrendRankDTO.from(row.rank()), new Ingredient(row.rank().targetId(),
				row.standardName(), row.description(), row.productCount()));
	}
}
