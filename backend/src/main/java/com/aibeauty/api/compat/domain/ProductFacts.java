package com.aibeauty.api.compat.domain;

import java.util.List;
import java.util.Set;

import com.aibeauty.api.product.domain.SkinType;

/**
 * 궁합 계산에 쓰는 상품 정보 (누구에게나 같은 값).
 *
 * @param skinTypes 적합 피부 타입 태그 (없으면 빈 집합 → 피부 타입 항목을 계산에서 뺀다)
 * @param concernCodes 피부 고민 태그 코드 (없으면 빈 집합 → 고민 항목을 뺀다)
 * @param ingredients 전성분 (표시 순서). 기피 성분이 "어떤 이름으로" 들어 있는지 알려주려고 표기 이름도 둔다
 * @param price 정가(원). 모르면 null → 가격 항목을 뺀다
 * @param dataSufficient 전성분이 완전하고 모든 성분이 표준 성분에 연결됐는지 (상품 상세의 데이터 부족과 같은 기준)
 * @param review 리뷰 경향. 리뷰 분석(6주차) 전에는 null → 리뷰 항목을 뺀다
 */
public record ProductFacts(
		long productId,
		Set<SkinType> skinTypes,
		Set<String> concernCodes,
		List<Line> ingredients,
		Integer price,
		boolean dataSufficient,
		ReviewTrend review) {

	public ProductFacts {
		skinTypes = Set.copyOf(skinTypes);
		concernCodes = Set.copyOf(concernCodes);
		ingredients = List.copyOf(ingredients);
	}

	/** @param ingredientId 연결된 표준 성분. 확인 안 된 성분이면 null */
	public record Line(String rawName, Long ingredientId) {
	}

	/**
	 * 내 고민을 언급한 분석 리뷰의 경향 (FR-REC-08).
	 *
	 * @param samples 분석 리뷰 수
	 * @param positiveRatio 긍정 비율 (0~1)
	 */
	public record ReviewTrend(int samples, double positiveRatio) {
	}
}
