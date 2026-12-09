package com.aibeauty.api.compat.api.dto;

import java.util.List;

import com.aibeauty.api.compat.domain.CompatResult;

/**
 * 상품 하나의 궁합 (상품 상세의 궁합 박스·상세 근거, FR-REC-01·02·09).
 *
 * @param score 0~100. 기피 성분 포함·데이터 부족이면 null (점수로 판정하지 않음)
 * @param reason 궁합 박스의 핵심 이유 한 줄
 * @param factors 상세 근거 (피부 고민·피부 타입·선호 성분·가격·리뷰 경향 순서)
 * @param avoided 들어 있는 기피 성분과 상품에 표기된 이름 (FR-REC-02)
 * @param notices 함께 보여줄 안내 (예: 민감한 편인데 기피 성분이 없을 때)
 */
public record ResCompatDTO(
		long productId,
		Badge badge,
		Double score,
		String reason,
		List<Factor> factors,
		List<AvoidedIngredient> avoided,
		List<String> notices,
		String disclaimer) {

	/** @param code GOOD 잘 맞아요 · CHECK 확인 필요 · AVOID 기피 성분 포함 · NO_DATA 데이터 부족 */
	public record Badge(String code, String label) {
	}

	/** @param available false면 정보가 없어 반영하지 않은 항목 (message에 이유) */
	public record Factor(String factor, boolean available, double score, double weight, String message) {
	}

	public record AvoidedIngredient(long ingredientId, String standardName, String rawName) {
	}

	public static ResCompatDTO from(CompatResult result) {
		return new ResCompatDTO(result.productId(), badge(result), result.totalScore(), result.reason(),
				result.factors().stream()
					.map(f -> new Factor(f.factor().name(), f.available(), f.score(), f.weight(), f.message()))
					.toList(),
				result.avoided().stream().map(a -> new AvoidedIngredient(a.ingredientId(), a.standardName(), a.rawName())).toList(),
				result.notices(), ResRecommendationDTO.DISCLAIMER);
	}

	static Badge badge(CompatResult result) {
		return new Badge(result.badge().name(), result.badge().label());
	}
}
