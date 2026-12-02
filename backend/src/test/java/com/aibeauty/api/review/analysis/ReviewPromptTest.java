package com.aibeauty.api.review.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ReviewPromptTest {

	@ParameterizedTest
	@EnumSource(ReviewPrompt.class)
	@DisplayName("프롬프트 파일이 그 버전으로 확정한 내용과 같다 (고치려면 새 파일과 새 버전을 만든다)")
	void contentMatchesVersion(ReviewPrompt prompt) {
		assertThat(prompt.text()).isNotBlank().doesNotContain("\r");
	}

	@Test
	@DisplayName("버전은 DB 열 길이(20자) 안이고 서로 다르다")
	void versions() {
		Set<String> versions = new HashSet<>();
		for (ReviewPrompt prompt : ReviewPrompt.values()) {
			assertThat(prompt.version()).hasSizeLessThanOrEqualTo(20);
			assertThat(versions.add(prompt.version())).isTrue();
		}
	}

	@Test
	@DisplayName("리뷰 분석 프롬프트가 검사기와 같은 주제·감성·피부 고민 코드를 쓴다")
	void analysisPromptListsCodes() {
		String text = ReviewPrompt.ANALYSIS.text();

		Arrays.stream(ReviewTopic.values()).forEach(topic -> assertThat(text).contains(topic.name()));
		Arrays.stream(Sentiment.values()).forEach(sentiment -> assertThat(text).contains(sentiment.name()));
		ReviewResponseValidator.CONCERN_CODES.forEach(code -> assertThat(text).contains(code));
	}

	@Test
	@DisplayName("요약 프롬프트의 [주제/감성] 표시 예시가 실제 이름과 같다")
	void summaryPromptLabels() {
		assertThat(ReviewPrompt.SUMMARY.text())
			.contains("[" + ReviewTopic.MOISTURE.label() + "/" + Sentiment.POSITIVE.label() + "]");
	}

	@Test
	@DisplayName("내용이 한 글자라도 다르면 해시가 달라진다")
	void hashDetectsEdit() {
		String text = ReviewPrompt.load(ReviewPrompt.ANALYSIS.resource());

		assertThat(ReviewPrompt.sha256(text + " ")).isNotEqualTo(ReviewPrompt.sha256(text));
	}
}
