package com.aibeauty.api.review.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.DisplayName;

class ClaimExpressionFilterTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "트러블을 치료해 줘요|치료", "부작용이 전혀 없어요|부작용 없음", "부작용 제로예요|부작용 없음",
			"100% 효과가 있어요|100%", "누구에게나 맞아요|누구에게나", "모든 피부에 좋아요|모든 피부", "확실히 효과가 있어요|확실한 효과",
			"바르면 즉시 개선돼요|즉시 개선", "피부 재생에 좋아요|재생", "아토피에 좋아요|아토피" })
	@DisplayName("효능을 단정하는 표현을 찾는다")
	void findsClaims(String text, String label) {
		assertThat(ClaimExpressionFilter.find(text)).contains(label);
	}

	@ParameterizedTest
	@ValueSource(strings = { "촉촉하다는 후기가 많아요", "끈적인다는 의견이 있어요", "건조한 피부에 잘 맞았다는 후기가 많아요", "가격이 부담된다는 의견이 있어요",
			"자극이 적었다는 후기가 많아요" })
	@DisplayName("리뷰 경향을 전하는 표현은 통과한다")
	void allowsTrendWording(String text) {
		assertThat(ClaimExpressionFilter.find(text)).isEmpty();
	}
}
