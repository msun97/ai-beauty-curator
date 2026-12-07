package com.aibeauty.api.compat.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.aibeauty.api.product.api.dto.ResProductCardDTO;

/**
 * 개인화 추천 결과 (FR-REC-02·03·04·09).
 *
 * @param category 카테고리별 추천이면 그 카테고리, 전체면 null
 * @param profileChanged 이 결과를 만든 뒤 피부 프로필(선호·기피 성분 포함)이 바뀌었는지. true면 화면은 다시 추천받기를 권한다
 * @param ruleChanged 이 결과를 만든 뒤 추천 기준(규칙 버전)이 바뀌었는지. true면 화면은 "추천 기준이 바뀌었어요"와 다시 추천받기를 권한다
 * @param disclaimer 궁합·추천 화면에 늘 보여줄 고지 (FR-REC-09)
 * @param items 순위 순서. 그 뒤 숨겨진 상품은 빠진다
 */
public record ResRecommendationDTO(
		long id,
		String ruleVersion,
		Instant createdAt,
		Category category,
		boolean profileChanged,
		boolean ruleChanged,
		Exclusion exclusion,
		String disclaimer,
		List<Item> items) {

	public static final String DISCLAIMER =
			"정보 기반 적합도이며 효능이나 안전성을 보장하지 않습니다. 피부 반응은 개인마다 다를 수 있습니다.";

	public record Category(String code, String name) {
	}

	/**
	 * @param total 추천에서 뺀 상품 수
	 * @param counts 이유별 개수 (AVOIDED_INGREDIENT, NOT_INTERESTED, INSUFFICIENT_DATA)
	 * @param messages 화면 안내 문구 (0개인 이유는 없음, FR-REC-04)
	 */
	public record Exclusion(int total, Map<String, Integer> counts, List<String> messages) {
	}

	/**
	 * @param badge 배지 코드와 이름 (GOOD 잘 맞아요, CHECK 확인 필요)
	 * @param reason 카드에 보여줄 핵심 이유 한 줄
	 * @param factors 상세에서 보여줄 항목별 근거 (피부 고민·피부 타입·선호 성분·가격·리뷰 경향 순서)
	 * @param feedback 지금 이 상품에 남아 있는 피드백 (INTERESTED | NOT_INTERESTED, 없으면 null). 추천을 만든 뒤 남긴 것도 보인다 (FR-REC-06)
	 */
	public record Item(int rank, ResProductCardDTO product, Badge badge, double score, String reason,
			List<Factor> factors, List<String> notices, String feedback) {
	}

	public record Badge(String code, String label) {
	}

	/** @param available false면 정보가 없어 반영하지 않은 항목 (message에 이유) */
	public record Factor(String factor, boolean available, double score, double weight, String message) {
	}
}
