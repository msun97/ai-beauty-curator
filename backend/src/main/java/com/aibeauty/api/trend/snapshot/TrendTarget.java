package com.aibeauty.api.trend.snapshot;

/** 트렌드 대상 (trend_snapshots.target_type) */
public enum TrendTarget {

	PRODUCT("product_id"),
	INGREDIENT("ingredient_id");

	/** trend_keywords · product_actions · trend_snapshot_items에서 대상을 가리키는 컬럼 */
	final String column;

	TrendTarget(String column) {
		this.column = column;
	}
}
