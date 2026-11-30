package com.aibeauty.api.profile.api.dto;

import java.util.List;

import com.aibeauty.api.product.domain.SkinType;
import com.aibeauty.api.profile.domain.SkinProfileRules;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 피부 프로필 저장·수정 (FR-PRF-01, 04). 전체 교체라 보내지 않은 목록은 비운다.
 * 피부 타입과 민감성만 필수이고, 나머지는 비워도 저장된다 (30초 안에 입력 - FR-PRF-01).
 * 코드가 실제로 있는지, 중복은 없는지, 예산 최소가 최대보다 크지 않은지는 서비스에서 검사한다.
 *
 * @param concerns 피부 고민 코드 (최대 3개)
 * @param interestCategories 관심 카테고리 코드
 */
public record ReqSkinProfileDTO(
		@NotNull(message = "피부 타입을 골라 주세요.")
		SkinType skinType,

		@NotNull(message = "민감성 여부를 골라 주세요.")
		Boolean sensitive,

		@Size(max = SkinProfileRules.MAX_CONCERNS,
				message = "피부 고민은 최대 " + SkinProfileRules.MAX_CONCERNS + "개까지 고를 수 있어요.")
		List<@NotBlank(message = "피부 고민을 다시 선택해 주세요.") String> concerns,

		@Min(value = 0, message = "예산은 0원 이상으로 입력해 주세요.")
		@Max(value = SkinProfileRules.MAX_BUDGET, message = "예산은 100만 원 이하로 입력해 주세요.")
		Integer budgetMin,

		@Min(value = 0, message = "예산은 0원 이상으로 입력해 주세요.")
		@Max(value = SkinProfileRules.MAX_BUDGET, message = "예산은 100만 원 이하로 입력해 주세요.")
		Integer budgetMax,

		@Size(max = 20, message = "관심 카테고리를 다시 선택해 주세요.")
		List<@NotBlank(message = "관심 카테고리를 다시 선택해 주세요.") String> interestCategories) {

	public List<String> concernsOrEmpty() {
		return concerns == null ? List.of() : concerns;
	}

	public List<String> interestCategoriesOrEmpty() {
		return interestCategories == null ? List.of() : interestCategories;
	}
}
