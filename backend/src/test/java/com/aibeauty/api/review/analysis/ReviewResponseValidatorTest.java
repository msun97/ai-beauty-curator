package com.aibeauty.api.review.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.aibeauty.api.review.analysis.ReviewAnalysisResult.ConcernMention;
import com.aibeauty.api.review.analysis.ReviewAnalysisResult.TopicMention;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.AnalysisRequest;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.ReviewInput;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.SummaryInput;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.SummaryRequest;
import com.aibeauty.api.review.analysis.ReviewResponseValidator.AnalysisValidation;
import com.aibeauty.api.review.analysis.ReviewResponseValidator.SummaryValidation;
import com.aibeauty.api.review.analysis.ReviewSummaryResult.Evidence;

/** 리뷰 본문과 LLM 응답은 모두 형식 검사용 문자열이며 실제 리뷰나 실제 응답이 아니다 */
class ReviewResponseValidatorTest {

	private static final AnalysisRequest ANALYSIS = ReviewPromptBuilder
		.analysis(List.of(new ReviewInput(1, "문장 가.  문장\n나."), new ReviewInput(2, "문장 다.")));

	private static final SummaryRequest SUMMARY = ReviewPromptBuilder.summary(List.of(
			new SummaryInput(1, List.of(new TopicMention(ReviewTopic.MOISTURE, Sentiment.POSITIVE, "근거 가"))),
			new SummaryInput(2, List.of(new TopicMention(ReviewTopic.PRICE, Sentiment.NEGATIVE, "근거 나"))),
			new SummaryInput(3, List.of(new TopicMention(ReviewTopic.SCENT, Sentiment.NEUTRAL, "근거 다")))));

	private static final String REVIEW_2_OK = """
			{"id":2,"sentiment":"NEUTRAL","topics":[],"concerns":[]}""";

	@Test
	@DisplayName("리뷰별 분석: 정상 응답은 결과로 만든다 (근거 문장은 공백 차이만 허용, 앞뒤 설명·코드 블록은 무시)")
	void analysisOk() {
		String response = """
				```json
				{"reviews":[{"id":1,"sentiment":"POSITIVE",
				  "topics":[{"topic":"MOISTURE","sentiment":"POSITIVE","evidence":"문장 나."},
				            {"topic":"PRICE","sentiment":"NEGATIVE","evidence":"문장 가. 문장"}],
				  "concerns":[{"code":"DRYNESS","sentiment":"POSITIVE"}],"extra":"무시"},
				 %s]}
				```""".formatted(REVIEW_2_OK);

		AnalysisValidation validation = ReviewResponseValidator.validateAnalysis(response, ANALYSIS);

		assertThat(validation.failures()).isEmpty();
		assertThat(validation.results()).hasSize(2);
		ReviewAnalysisResult first = validation.results().get(0);
		assertThat(first.reviewId()).isEqualTo(1);
		assertThat(first.sentiment()).isEqualTo(Sentiment.POSITIVE);
		assertThat(first.topics()).containsExactly(new TopicMention(ReviewTopic.MOISTURE, Sentiment.POSITIVE, "문장 나."),
				new TopicMention(ReviewTopic.PRICE, Sentiment.NEGATIVE, "문장 가. 문장"));
		assertThat(first.concerns()).containsExactly(new ConcernMention("DRYNESS", Sentiment.POSITIVE));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"{\"id\":1,\"sentiment\":\"GOOD\",\"topics\":[],\"concerns\":[]}|감성",
			"{\"id\":1,\"sentiment\":\"POSITIVE\",\"concerns\":[]}|topics",
			"{\"id\":1,\"sentiment\":\"POSITIVE\",\"topics\":[{\"topic\":\"COLOR\",\"sentiment\":\"POSITIVE\",\"evidence\":\"문장 가.\"}],\"concerns\":[]}|주제",
			"{\"id\":1,\"sentiment\":\"POSITIVE\",\"topics\":[{\"topic\":\"SCENT\",\"sentiment\":\"POSITIVE\",\"evidence\":\"지어낸 문장\"}],\"concerns\":[]}|본문에 없음",
			"{\"id\":1,\"sentiment\":\"POSITIVE\",\"topics\":[{\"topic\":\"SCENT\",\"sentiment\":\"POSITIVE\",\"evidence\":\"\"}],\"concerns\":[]}|비어 있음",
			"{\"id\":1,\"sentiment\":\"POSITIVE\",\"topics\":[{\"topic\":\"SCENT\",\"sentiment\":\"POSITIVE\",\"evidence\":\"문장 가.\"},{\"topic\":\"SCENT\",\"sentiment\":\"NEGATIVE\",\"evidence\":\"문장 가.\"}],\"concerns\":[]}|두 번",
			"{\"id\":1,\"sentiment\":\"POSITIVE\",\"topics\":[],\"concerns\":[{\"code\":\"ACNE\",\"sentiment\":\"POSITIVE\"}]}|피부 고민" })
	@DisplayName("리뷰별 분석: 틀린 리뷰만 실패로 돌리고, 나머지 리뷰는 통과시킨다")
	void analysisItemFailure(String review1, String reason) {
		String response = "{\"reviews\":[" + review1 + "," + REVIEW_2_OK + "]}";

		AnalysisValidation validation = ReviewResponseValidator.validateAnalysis(response, ANALYSIS);

		assertThat(validation.results()).extracting(ReviewAnalysisResult::reviewId).containsExactly(2L);
		assertThat(validation.failures()).containsOnlyKeys(1L);
		assertThat(validation.failures().get(1L)).contains(reason);
	}

	@Test
	@DisplayName("리뷰별 분석: 빠진 리뷰·두 번 나온 리뷰는 실패, 보내지 않은 id는 버린다")
	void analysisMissingAndDuplicate() {
		String duplicate = "{\"reviews\":[" + REVIEW_2_OK + "," + REVIEW_2_OK
				+ ",{\"id\":99,\"sentiment\":\"POSITIVE\",\"topics\":[],\"concerns\":[]}]}";

		AnalysisValidation validation = ReviewResponseValidator.validateAnalysis(duplicate, ANALYSIS);

		assertThat(validation.results()).isEmpty();
		assertThat(validation.failures()).containsEntry(1L, "응답에 없음")
			.containsEntry(2L, "응답에 같은 리뷰가 두 번 있음")
			.doesNotContainKey(99L);
	}

	@Test
	@DisplayName("리뷰별 분석: JSON이 아니거나 reviews 배열이 없으면 보낸 리뷰 모두 실패")
	void analysisBrokenJson() {
		for (String response : List.of("분석할 수 없습니다", "{\"reviews\":[", "{\"result\":[]}")) {
			AnalysisValidation validation = ReviewResponseValidator.validateAnalysis(response, ANALYSIS);

			assertThat(validation.results()).isEmpty();
			assertThat(validation.failures()).containsOnlyKeys(1L, 2L);
		}
	}

	@Test
	@DisplayName("세 줄 요약: 정상 응답은 결과로 만든다")
	void summaryOk() {
		SummaryValidation validation = ReviewResponseValidator.validateSummary(summary("촉촉하다는 후기가 많아요",
				"[{\"reviewId\":1,\"sentence\":\"근거 가\"},{\"reviewId\":3,\"sentence\":\"근거  다\"}]"), SUMMARY);

		assertThat(validation.failure()).isNull();
		ReviewSummaryResult result = validation.result().orElseThrow();
		assertThat(result.lines()).hasSize(3);
		assertThat(result.lines().get(0).text()).isEqualTo("촉촉하다는 후기가 많아요");
		assertThat(result.lines().get(0).evidences()).containsExactly(new Evidence(1, "근거 가"),
				new Evidence(3, "근거  다"));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "트러블을 치료해 줘요|[{\"reviewId\":1,\"sentence\":\"근거 가\"}]|단정 표현",
			"촉촉해요|[{\"reviewId\":9,\"sentence\":\"근거 가\"}]|보내지 않은 리뷰",
			"촉촉해요|[{\"reviewId\":2,\"sentence\":\"근거 가\"}]|그 리뷰에 없음", "촉촉해요|[]|근거",
			"촉촉해요|[{\"reviewId\":\"1\",\"sentence\":\"근거 가\"}]|숫자가 아님" })
	@DisplayName("세 줄 요약: 단정 표현, 없는 리뷰·문장을 근거로 쓴 요약은 실패")
	void summaryFailure(String firstLine, String evidence, String reason) {
		SummaryValidation validation = ReviewResponseValidator.validateSummary(summary(firstLine, evidence), SUMMARY);

		assertThat(validation.result()).isEmpty();
		assertThat(validation.failure()).contains(reason);
	}

	@Test
	@DisplayName("세 줄 요약: 문장이 3개가 아니거나 너무 길면 실패")
	void summaryShape() {
		String twoLines = "{\"lines\":[" + line("가", "[{\"reviewId\":1,\"sentence\":\"근거 가\"}]") + ","
				+ line("나", "[{\"reviewId\":1,\"sentence\":\"근거 가\"}]") + "]}";
		String tooLong = summary("가".repeat(ReviewResponseValidator.MAX_SUMMARY_LINE_LENGTH + 1),
				"[{\"reviewId\":1,\"sentence\":\"근거 가\"}]");

		assertThat(ReviewResponseValidator.validateSummary(twoLines, SUMMARY).failure()).contains("3개");
		assertThat(ReviewResponseValidator.validateSummary(tooLong, SUMMARY).failure()).contains("넘음");
	}

	/** 첫 줄만 바꾸고 나머지 두 줄은 정상인 요약 응답 */
	private static String summary(String firstLine, String firstEvidence) {
		return "{\"lines\":[" + line(firstLine, firstEvidence) + ","
				+ line("가격이 부담된다는 의견이 있어요", "[{\"reviewId\":2,\"sentence\":\"근거 나\"}]") + ","
				+ line("향은 의견이 갈려요", "[{\"reviewId\":3,\"sentence\":\"근거 다\"}]") + "]}";
	}

	private static String line(String text, String evidence) {
		return "{\"text\":\"" + text + "\",\"evidence\":" + evidence + "}";
	}
}
