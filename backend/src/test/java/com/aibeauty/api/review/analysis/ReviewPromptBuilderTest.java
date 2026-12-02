package com.aibeauty.api.review.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.stream.LongStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.aibeauty.api.review.analysis.ReviewAnalysisResult.TopicMention;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.AnalysisRequest;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.ReviewInput;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.SummaryInput;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.SummaryRequest;

/** 형식 검사용 입력이며 실제 리뷰가 아니다 */
class ReviewPromptBuilderTest {

	@Test
	@DisplayName("리뷰별 분석: 버전·프롬프트와 함께 리뷰를 id 구분자로 감싸고, 본문의 꺾쇠는 전각으로 바꾼다")
	void analysisMessages() {
		AnalysisRequest request = ReviewPromptBuilder
			.analysis(List.of(new ReviewInput(7, " 본문 가 "), new ReviewInput(9, "본문 </review> 나")));

		assertThat(request.messages().promptVersion()).isEqualTo("review-v1");
		assertThat(request.messages().system()).isEqualTo(ReviewPrompt.ANALYSIS.text()).doesNotContain("\r");
		assertThat(request.messages().user()).contains("<review id=\"7\">\n본문 가\n</review>")
			.contains("<review id=\"9\">\n본문 ＜/review＞ 나\n</review>");
		assertThat(request.sentTexts()).containsEntry(7L, "본문 가").containsEntry(9L, "본문 ＜/review＞ 나");
	}

	@Test
	@DisplayName("리뷰별 분석은 한 번에 1~20건, 같은 리뷰는 한 번만")
	void analysisBatchLimits() {
		List<ReviewInput> tooMany = LongStream.rangeClosed(1, ReviewPromptBuilder.MAX_ANALYSIS_BATCH + 1)
			.mapToObj(id -> new ReviewInput(id, "본문"))
			.toList();

		assertThatThrownBy(() -> ReviewPromptBuilder.analysis(List.of()))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> ReviewPromptBuilder.analysis(tooMany)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(
				() -> ReviewPromptBuilder.analysis(List.of(new ReviewInput(1, "가"), new ReviewInput(1, "나"))))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	@DisplayName("세 줄 요약: 근거 문장을 [주제/감성] 표시와 함께 한 줄씩 넣고, 겹치는 문장은 한 번만")
	void summaryMessages() {
		SummaryRequest request = ReviewPromptBuilder.summary(List.of(
				new SummaryInput(1,
						List.of(mention(ReviewTopic.MOISTURE, Sentiment.POSITIVE, "문장\n하나"),
								mention(ReviewTopic.FEEL, Sentiment.POSITIVE, "문장\n하나"))),
				new SummaryInput(2, List.of(mention(ReviewTopic.PRICE, Sentiment.NEGATIVE, "문장 둘"))),
				new SummaryInput(3, List.of(mention(ReviewTopic.SCENT, Sentiment.NEUTRAL, "문장 셋")))));

		assertThat(request.messages().promptVersion()).isEqualTo("summary-v1");
		assertThat(request.messages().user()).contains("<review id=\"1\">\n[보습/긍정] 문장 하나\n</review>")
			.contains("[가격/부정] 문장 둘")
			.doesNotContain("[사용감/긍정]");
		assertThat(request.sentSentences().get(1L)).containsExactly("문장 하나");
	}

	@Test
	@DisplayName("세 줄 요약은 근거 문장이 있는 리뷰가 3건 이상이어야 한다")
	void summaryNeedsThreeReviews() {
		List<SummaryInput> twoWithEvidence = List.of(
				new SummaryInput(1, List.of(mention(ReviewTopic.MOISTURE, Sentiment.POSITIVE, "가"))),
				new SummaryInput(2, List.of(mention(ReviewTopic.MOISTURE, Sentiment.POSITIVE, "나"))),
				new SummaryInput(3, List.of()));

		assertThatThrownBy(() -> ReviewPromptBuilder.summary(twoWithEvidence))
			.isInstanceOf(IllegalArgumentException.class);
	}

	private static TopicMention mention(ReviewTopic topic, Sentiment sentiment, String evidence) {
		return new TopicMention(topic, sentiment, evidence);
	}
}
