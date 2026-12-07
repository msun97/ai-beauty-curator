package com.aibeauty.api.compare.api.dto;

import java.util.List;

import com.aibeauty.api.compare.application.CompareViewService;
import com.aibeauty.api.compat.api.dto.ResCompatDTO;
import com.aibeauty.api.product.api.dto.ResProductCardDTO;

/**
 * 비교 화면 (FR-CMP-02).
 *
 * @param products 보낸 순서대로 (열 순서)
 * @param mixedCategory 카테고리가 다른 상품이 섞여 있으면 true
 * @param unavailableProductIds 없거나 숨긴 상품. 화면은 브라우저 비교 목록에서 지운다
 * @param compatStatus AVAILABLE 궁합 있음 · LOGIN_REQUIRED 비회원 · CONSENT_REQUIRED 피부 정보 동의 필요 · PROFILE_REQUIRED 피부 프로필 입력 필요
 */
public record ResCompareDTO(List<Product> products, boolean mixedCategory, List<Long> unavailableProductIds,
		String compatStatus) {

	public static ResCompareDTO from(CompareViewService.Comparison comparison) {
		return new ResCompareDTO(comparison.columns().stream().map(Product::from).toList(), comparison.mixedCategory(),
				comparison.unavailableProductIds(), comparison.compatStatus().name());
	}

	/**
	 * @param ingredients 전성분 (표시 순서대로)
	 * @param reviewTopics 리뷰 주제별 경향. 아직 집계 전이면 빈 목록
	 * @param compat 궁합 결과. compatStatus가 AVAILABLE이 아니면 null
	 */
	public record Product(ResProductCardDTO product, List<Ingredient> ingredients, List<ReviewTopic> reviewTopics,
			ResCompatDTO compat) {

		static Product from(CompareViewService.Column column) {
			return new Product(ResProductCardDTO.from(column.product()),
					column.ingredients().stream().map(Ingredient::from).toList(),
					column.reviewTopics().stream().map(ReviewTopic::from).toList(),
					column.compat() == null ? null : ResCompatDTO.from(column.compat()));
		}
	}

	/**
	 * @param order 표시 순서 (1부터)
	 * @param rawName 제품에 표기된 이름 그대로
	 * @param ingredientId 매칭된 표준 성분. 매칭 전이면 null
	 * @param common 비교하는 모든 상품에 든 성분이면 true, 아니면 차이 성분
	 * @param avoided 내 기피 성분이면 true (강조 표시). 궁합을 볼 수 없으면 늘 false
	 */
	public record Ingredient(int order, String rawName, Long ingredientId, String standardName, boolean common,
			boolean avoided) {

		static Ingredient from(CompareViewService.Ingredient line) {
			return new Ingredient(line.order(), line.rawName(), line.ingredientId(), line.standardName(), line.common(),
					line.avoided());
		}
	}

	/** @param label 화면 이름 (보습, 발림성 등) */
	public record ReviewTopic(String topic, String label, int positive, int neutral, int negative) {

		static ReviewTopic from(CompareViewService.TopicStat stat) {
			return new ReviewTopic(stat.topic().name(), stat.topic().label(), stat.positive(), stat.neutral(),
					stat.negative());
		}
	}
}
