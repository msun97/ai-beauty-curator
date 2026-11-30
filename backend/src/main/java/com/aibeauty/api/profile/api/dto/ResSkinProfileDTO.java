package com.aibeauty.api.profile.api.dto;

import java.time.Instant;
import java.util.List;

/**
 * 피부 프로필 (FR-PRF-04). 코드와 이름을 함께 내려 화면이 따로 바꾸지 않아도 되게 한다.
 * 예산은 입력하지 않았으면 null.
 */
public record ResSkinProfileDTO(
		CodeName skinType,
		boolean sensitive,
		List<CodeName> concerns,
		Integer budgetMin,
		Integer budgetMax,
		List<CodeName> interestCategories,
		Instant updatedAt) {

	public record CodeName(String code, String name) {
	}
}
