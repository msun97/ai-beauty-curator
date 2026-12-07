package com.aibeauty.api.trend.query;

/**
 * 성분 순위 항목.
 *
 * @param description 일반적 특성. 없으면 null
 * @param productCount 이 성분이 들어간 노출 중인 상품 수
 */
public record TrendIngredientRow(TrendRankRow rank, String standardName, String description, long productCount) {
}
