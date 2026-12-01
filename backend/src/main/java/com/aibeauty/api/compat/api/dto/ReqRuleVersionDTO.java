package com.aibeauty.api.compat.api.dto;

import com.aibeauty.api.compat.domain.ScoringRule;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 새 궁합 점수 규칙 버전 (FR-ADM-08). 숫자(가중치·기준값)만 바꿀 수 있고, 계산 방식이 바뀌면 코드와 마이그레이션으로 처리한다.
 * 가중치 합이 100인지는 서비스에서 검사한다. 새 버전은 비활성으로 만들어지고, 활성화는 따로 한다.
 *
 * @param version v1.1처럼 v숫자.숫자
 * @param changeNote 무엇을 왜 바꿨는지 (버전별 변경 내용 확인용)
 */
public record ReqRuleVersionDTO(
		@NotBlank(message = "버전 이름을 입력해 주세요.")
		@Pattern(regexp = "v\\d{1,3}\\.\\d{1,3}", message = "버전 이름은 v1.1처럼 적어 주세요.")
		String version,

		@NotNull(message = "가중치를 입력해 주세요.") @Valid
		Weights weights,

		@NotNull(message = "기준값을 입력해 주세요.") @Valid
		Thresholds thresholds,

		@NotBlank(message = "변경 내용을 적어 주세요.")
		@Size(max = 1000, message = "변경 내용은 1000자까지 적을 수 있어요.")
		String changeNote) {

	private static final String WEIGHT_RANGE = "가중치는 0~100 사이로 입력해 주세요.";
	private static final String SCORE_RANGE = "0~100 사이로 입력해 주세요.";
	private static final String RATIO_RANGE = "0~1 사이로 입력해 주세요.";

	/** 항목별 가중치 (합 100) */
	public record Weights(
			@NotNull(message = WEIGHT_RANGE) @DecimalMin(value = "0", message = WEIGHT_RANGE) @DecimalMax(value = "100", message = WEIGHT_RANGE)
			Double concern,
			@NotNull(message = WEIGHT_RANGE) @DecimalMin(value = "0", message = WEIGHT_RANGE) @DecimalMax(value = "100", message = WEIGHT_RANGE)
			Double skinType,
			@NotNull(message = WEIGHT_RANGE) @DecimalMin(value = "0", message = WEIGHT_RANGE) @DecimalMax(value = "100", message = WEIGHT_RANGE)
			Double preferred,
			@NotNull(message = WEIGHT_RANGE) @DecimalMin(value = "0", message = WEIGHT_RANGE) @DecimalMax(value = "100", message = WEIGHT_RANGE)
			Double price,
			@NotNull(message = WEIGHT_RANGE) @DecimalMin(value = "0", message = WEIGHT_RANGE) @DecimalMax(value = "100", message = WEIGHT_RANGE)
			Double review) {

		public double sum() {
			return concern + skinType + preferred + price + review;
		}

		public ScoringRule.Weights toDomain() {
			return new ScoringRule.Weights(concern, skinType, preferred, price, review);
		}
	}

	/** 기준값 (항목 뜻은 docs/scoring.md 2장) */
	public record Thresholds(
			@NotNull(message = SCORE_RANGE) @DecimalMin(value = "0", message = SCORE_RANGE) @DecimalMax(value = "100", message = SCORE_RANGE)
			Double good,
			@NotNull(message = SCORE_RANGE) @DecimalMin(value = "0", message = SCORE_RANGE) @DecimalMax(value = "100", message = SCORE_RANGE)
			Double minAvailableWeight,
			@NotNull(message = SCORE_RANGE) @DecimalMin(value = "0", message = SCORE_RANGE) @DecimalMax(value = "100", message = SCORE_RANGE)
			Double preferredOne,
			@NotNull(message = RATIO_RANGE) @DecimalMin(value = "0", message = RATIO_RANGE) @DecimalMax(value = "1", message = RATIO_RANGE)
			Double priceTolerance,
			@NotNull(message = SCORE_RANGE) @DecimalMin(value = "0", message = SCORE_RANGE) @DecimalMax(value = "100", message = SCORE_RANGE)
			Double priceNear,
			@NotNull(message = "0~1000 사이로 입력해 주세요.") @Min(value = 0, message = "0~1000 사이로 입력해 주세요.") @Max(value = 1000, message = "0~1000 사이로 입력해 주세요.")
			Integer reviewMinSamples,
			@NotNull(message = RATIO_RANGE) @DecimalMin(value = "0", message = RATIO_RANGE) @DecimalMax(value = "1", message = RATIO_RANGE)
			Double reviewSmallSampleFactor) {

		public ScoringRule.Thresholds toDomain() {
			return new ScoringRule.Thresholds(good, minAvailableWeight, preferredOne, priceTolerance, priceNear,
					reviewMinSamples, reviewSmallSampleFactor);
		}
	}
}
