package com.aibeauty.api.compat.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 추천 제외 정책 (FR-REC-03·04·06, docs/scoring.md 제외 정책).
 * 점수로 줄 세우기 전에 후보에서 뺀다. 추천과 "비슷한 제품 중 잘 맞는 제품"(FR-REC-05)에만 쓰고,
 * 트렌드 피드·검색에서는 숨기지 않고 배지로 알린다 (기획서 5.3).
 *
 * <p>판정 순서(ExclusionReason 선언 순서): 기피 성분 → 관심 없어요 → 데이터 부족. 한 상품은 처음 걸린 이유 하나로 센다.
 * "확인 필요" 상품은 빼지 않는다 (점수순으로 뒤에 놓일 뿐).
 */
public final class ExclusionPolicy {

	private ExclusionPolicy() {
	}

	/**
	 * @param products 노출 중인 후보 상품 (숨긴 상품은 불러올 때 이미 빠져 있다)
	 * @param notInterested "관심 없어요"를 누른 상품 ID
	 */
	public static ExclusionResult apply(ScoringProfile profile, Collection<ProductFacts> products, Set<Long> notInterested) {
		List<ProductFacts> candidates = new ArrayList<>();
		Map<ExclusionReason, Integer> counts = new EnumMap<>(ExclusionReason.class);
		for (ProductFacts product : products) {
			ExclusionReason reason = reasonOf(profile, product, notInterested);
			if (reason == null) {
				candidates.add(product);
			}
			else {
				counts.merge(reason, 1, Integer::sum);
			}
		}
		return new ExclusionResult(candidates, counts);
	}

	/** 빼는 이유. 후보로 남으면 null */
	static ExclusionReason reasonOf(ScoringProfile profile, ProductFacts product, Set<Long> notInterested) {
		if (AvoidedIngredients.contains(profile, product)) {
			return ExclusionReason.AVOIDED_INGREDIENT;
		}
		if (notInterested.contains(product.productId())) {
			return ExclusionReason.NOT_INTERESTED;
		}
		if (!product.dataSufficient()) {
			return ExclusionReason.INSUFFICIENT_DATA;
		}
		return null;
	}
}
