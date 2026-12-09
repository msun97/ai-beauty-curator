package com.aibeauty.api.profile.api.dto;

import java.util.List;

/**
 * 피부 프로필 입력 선택지 (4주차, FR-PRF-01). 비회원도 프로필을 입력하므로(FR-PRF-05) 로그인 없이 조회한다.
 * 피부 타입·고민·카테고리는 코드로 저장하고, 화면은 name과 description을 보여준다.
 */
public record ResSkinProfileOptionsDTO(
		List<SkinTypeOption> skinTypes,
		Sensitivity sensitivity,
		List<ConcernOption> concerns,
		List<CategoryOption> categories,
		Limits limits) {

	public record SkinTypeOption(String code, String name, String description) {
	}

	public record Sensitivity(String description) {
	}

	public record ConcernOption(String code, String name, String description) {
	}

	public record CategoryOption(String code, String name) {
	}

	public record Limits(int maxConcerns, int maxAvoidedIngredients, int maxPreferredIngredients, int maxBudget) {
	}
}
