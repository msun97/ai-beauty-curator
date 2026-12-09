package com.aibeauty.api.review.analysis;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * LLM에 응답 형식으로 넘기는 JSON 스키마 (구조화 출력). 프롬프트의 [출력 형식]과 같은 구조다.
 * <p>
 * 스키마는 형식만 강제한다. 근거 문장이 원문에 있는지, 리뷰 id가 보낸 것인지 같은 내용 검사는 {@link ReviewResponseValidator}가 한다.
 */
public final class ReviewResponseSchemas {

	private ReviewResponseSchemas() {
	}

	public static Map<String, Object> analysis() {
		Map<String, Object> topic = object(Map.of("topic", enumOf(names(ReviewTopic.values())), "sentiment", sentiment(),
				"evidence", Map.of("type", "string")));
		Map<String, Object> concern = object(Map.of("code",
				enumOf(ReviewResponseValidator.CONCERN_CODES.stream().sorted().toList()), "sentiment", sentiment()));
		Map<String, Object> review = object(Map.of("id", Map.of("type", "integer"), "sentiment", sentiment(), "topics",
				arrayOf(topic), "concerns", arrayOf(concern)));
		return object(Map.of("reviews", arrayOf(review)));
	}

	public static Map<String, Object> summary() {
		Map<String, Object> evidence = object(
				Map.of("reviewId", Map.of("type", "integer"), "sentence", Map.of("type", "string")));
		Map<String, Object> line = object(Map.of("text", Map.of("type", "string"), "evidence", arrayOf(evidence)));
		return object(Map.of("lines", arrayOf(line)));
	}

	/** 모든 필드 필수, 정의하지 않은 필드 금지 */
	private static Map<String, Object> object(Map<String, Object> properties) {
		return Map.of("type", "object", "properties", properties, "required", properties.keySet().stream().sorted().toList(),
				"additionalProperties", false);
	}

	private static Map<String, Object> arrayOf(Map<String, Object> items) {
		return Map.of("type", "array", "items", items);
	}

	private static Map<String, Object> enumOf(List<String> values) {
		return Map.of("type", "string", "enum", values);
	}

	private static Map<String, Object> sentiment() {
		return enumOf(names(Sentiment.values()));
	}

	private static List<String> names(Enum<?>[] values) {
		return Arrays.stream(values).map(Enum::name).toList();
	}
}
