package com.aibeauty.api.compat.domain;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 상품에 든 내 기피 성분 찾기. 점수 계산기(AVOID 판정)와 제외 정책이 같은 기준을 쓰도록 한 곳에 둔다.
 * 표준 성분 ID가 같으면 기피 성분이다 (별칭·표기가 달라도 같은 성분 - FR-ING-02).
 * 확인 안 된(표준 성분에 연결되지 않은) 성분은 여기서 판단하지 않는다 (데이터 부족으로 따로 다룬다).
 */
public final class AvoidedIngredients {

	private AvoidedIngredients() {
	}

	/** 들어 있는 기피 성분 (전성분 순서, 같은 성분이 여러 줄이면 첫 줄 하나) */
	public static List<CompatResult.AvoidedHit> find(ScoringProfile profile, ProductFacts product) {
		List<CompatResult.AvoidedHit> hits = new ArrayList<>();
		if (profile.avoided().isEmpty()) {
			return hits;
		}
		Set<Long> seen = new LinkedHashSet<>();
		for (ProductFacts.Line line : product.ingredients()) {
			Long id = line.ingredientId();
			if (id != null && profile.avoided().containsKey(id) && seen.add(id)) {
				hits.add(new CompatResult.AvoidedHit(id, profile.avoided().get(id), line.rawName()));
			}
		}
		return hits;
	}

	public static boolean contains(ScoringProfile profile, ProductFacts product) {
		return !find(profile, product).isEmpty();
	}
}
