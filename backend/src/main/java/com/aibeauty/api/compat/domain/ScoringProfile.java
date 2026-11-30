package com.aibeauty.api.compat.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.aibeauty.api.product.domain.SkinType;

/**
 * 궁합 계산에 쓰는 프로필 사본 (FR-REC-07: 추천 결과에 profile_snapshot으로 그대로 저장해 같은 결과를 재현한다).
 *
 * @param concerns 피부 고민 코드 → 이름 (근거 문구에 이름을 쓴다)
 * @param budgetMin 예산 최소(원). 입력하지 않았으면 null
 * @param budgetMax 예산 최대(원). 입력하지 않았으면 null
 * @param preferred 선호 성분 ID → 표준명
 * @param avoided 기피 성분 ID → 표준명
 */
public record ScoringProfile(
		SkinType skinType,
		boolean sensitive,
		Map<String, String> concerns,
		Integer budgetMin,
		Integer budgetMax,
		Map<Long, String> preferred,
		Map<Long, String> avoided) {

	/** 근거 문구의 순서가 늘 같도록(재현성) 넘겨받은 순서를 지켜 복사한다 */
	public ScoringProfile {
		concerns = Collections.unmodifiableMap(new LinkedHashMap<>(concerns));
		preferred = Collections.unmodifiableMap(new LinkedHashMap<>(preferred));
		avoided = Collections.unmodifiableMap(new LinkedHashMap<>(avoided));
	}

	public boolean hasBudget() {
		return budgetMin != null || budgetMax != null;
	}
}
