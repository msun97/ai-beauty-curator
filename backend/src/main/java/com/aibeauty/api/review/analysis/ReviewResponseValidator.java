package com.aibeauty.api.review.analysis;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.aibeauty.api.review.analysis.ReviewAnalysisResult.ConcernMention;
import com.aibeauty.api.review.analysis.ReviewAnalysisResult.TopicMention;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.AnalysisRequest;
import com.aibeauty.api.review.analysis.ReviewPromptBuilder.SummaryRequest;
import com.aibeauty.api.review.analysis.ReviewSummaryResult.Evidence;
import com.aibeauty.api.review.analysis.ReviewSummaryResult.Line;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * LLM 응답을 정해진 JSON 구조와 대조해, 통과한 것만 결과로 만든다 (NFR-AI-01). 실패 사유에는 리뷰 원문을 담지 않는다.
 * <p>
 * 근거 문장은 실제로 보낸 텍스트에 그대로 들어 있어야 한다 (공백 차이만 허용). LLM이 원문에 없는 문장을 지어내면 여기서 걸러진다.
 */
public final class ReviewResponseValidator {

	/** 피부 고민 코드. DB 시드(skin_concerns)와 프롬프트(review-analysis)에 적힌 값과 같아야 한다 */
	public static final Set<String> CONCERN_CODES = Set.of("DRYNESS", "TROUBLE", "OILINESS", "PORE", "DEAD_SKIN",
			"REDNESS", "ELASTICITY", "DULLNESS");
	public static final int SUMMARY_LINES = 3;
	/** 요약 한 줄 최대 길이. 프롬프트는 40자를 요구하고, 조금 넘는 것까지는 받아 준다 */
	public static final int MAX_SUMMARY_LINE_LENGTH = 60;
	public static final int MAX_EVIDENCES_PER_LINE = 3;
	static final int MAX_EVIDENCE_LENGTH = 1000;

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private ReviewResponseValidator() {
	}

	/**
	 * @param results 검사를 통과한 리뷰
	 * @param failures 통과하지 못한 리뷰 id와 사유 (보낸 리뷰는 둘 중 한쪽에 반드시 있다)
	 */
	public record AnalysisValidation(List<ReviewAnalysisResult> results, Map<Long, String> failures) {
	}

	/** @param failure 통과하지 못한 사유 (통과하면 null) */
	public record SummaryValidation(Optional<ReviewSummaryResult> result, String failure) {

		static SummaryValidation ok(ReviewSummaryResult result) {
			return new SummaryValidation(Optional.of(result), null);
		}

		static SummaryValidation fail(String failure) {
			return new SummaryValidation(Optional.empty(), failure);
		}
	}

	/** 형식이 틀린 항목. 실패 사유로 쓴다 */
	private static final class Invalid extends RuntimeException {

		Invalid(String message) {
			super(message, null, false, false);
		}
	}

	public static AnalysisValidation validateAnalysis(String response, AnalysisRequest request) {
		Map<Long, String> sent = request.sentTexts();
		Map<Long, String> failures = new LinkedHashMap<>();
		JsonNode reviews;
		try {
			reviews = array(parse(response), "reviews");
		}
		catch (Invalid e) {
			sent.keySet().forEach(id -> failures.put(id, e.getMessage()));
			return new AnalysisValidation(List.of(), failures);
		}

		Map<Long, ReviewAnalysisResult> passed = new LinkedHashMap<>();
		Set<Long> seen = new HashSet<>();
		for (JsonNode item : reviews.values()) {
			JsonNode idNode = item.get("id");
			if (idNode == null || !idNode.isIntegralNumber() || !idNode.canConvertToLong()) {
				continue; // 어느 리뷰인지 알 수 없는 항목: 그 리뷰는 아래에서 "응답에 없음"이 된다
			}
			long id = idNode.longValue();
			if (!sent.containsKey(id)) {
				continue; // 보내지 않은 id는 버린다
			}
			if (!seen.add(id)) {
				passed.remove(id);
				failures.put(id, "응답에 같은 리뷰가 두 번 있음");
				continue;
			}
			try {
				passed.put(id, review(id, item, sent.get(id)));
			}
			catch (Invalid e) {
				failures.put(id, e.getMessage());
			}
		}
		for (Long id : sent.keySet()) {
			if (!passed.containsKey(id)) {
				failures.putIfAbsent(id, "응답에 없음");
			}
		}
		return new AnalysisValidation(List.copyOf(passed.values()), failures);
	}

	public static SummaryValidation validateSummary(String response, SummaryRequest request) {
		try {
			JsonNode lines = array(parse(response), "lines");
			if (lines.size() != SUMMARY_LINES) {
				throw new Invalid("요약 문장이 " + SUMMARY_LINES + "개가 아님: " + lines.size());
			}
			List<Line> result = new ArrayList<>();
			for (JsonNode line : lines.values()) {
				result.add(summaryLine(line, request.sentSentences()));
			}
			return SummaryValidation.ok(new ReviewSummaryResult(result));
		}
		catch (Invalid e) {
			return SummaryValidation.fail(e.getMessage());
		}
	}

	private static ReviewAnalysisResult review(long id, JsonNode item, String sentText) {
		Sentiment sentiment = sentiment(item.get("sentiment"));
		String normalizedText = normalize(sentText);

		List<TopicMention> topics = new ArrayList<>();
		Set<ReviewTopic> topicSeen = EnumSet.noneOf(ReviewTopic.class);
		for (JsonNode topicNode : array(item, "topics").values()) {
			ReviewTopic topic = code(ReviewTopic.class, topicNode.get("topic"), "주제");
			if (!topicSeen.add(topic)) {
				throw new Invalid("같은 주제가 두 번 있음: " + topic);
			}
			String evidence = text(topicNode.get("evidence"), "근거 문장");
			if (evidence.length() > MAX_EVIDENCE_LENGTH || !normalizedText.contains(normalize(evidence))) {
				throw new Invalid("근거 문장이 리뷰 본문에 없음: " + topic);
			}
			topics.add(new TopicMention(topic, sentiment(topicNode.get("sentiment")), evidence));
		}

		List<ConcernMention> concerns = new ArrayList<>();
		Set<String> concernSeen = new HashSet<>();
		for (JsonNode concernNode : array(item, "concerns").values()) {
			String code = text(concernNode.get("code"), "피부 고민");
			if (!CONCERN_CODES.contains(code)) {
				throw new Invalid("알 수 없는 피부 고민 코드");
			}
			if (!concernSeen.add(code)) {
				throw new Invalid("같은 피부 고민이 두 번 있음: " + code);
			}
			concerns.add(new ConcernMention(code, sentiment(concernNode.get("sentiment"))));
		}
		return new ReviewAnalysisResult(id, sentiment, topics, concerns);
	}

	private static Line summaryLine(JsonNode line, Map<Long, Set<String>> sentSentences) {
		String text = text(line.get("text"), "요약 문장");
		if (text.length() > MAX_SUMMARY_LINE_LENGTH) {
			throw new Invalid("요약 문장이 " + MAX_SUMMARY_LINE_LENGTH + "자를 넘음");
		}
		List<String> claims = ClaimExpressionFilter.find(text);
		if (!claims.isEmpty()) {
			throw new Invalid("단정 표현: " + String.join(", ", claims));
		}
		JsonNode evidenceNodes = array(line, "evidence");
		if (evidenceNodes.isEmpty() || evidenceNodes.size() > MAX_EVIDENCES_PER_LINE) {
			throw new Invalid("요약 문장의 근거가 1~" + MAX_EVIDENCES_PER_LINE + "개가 아님");
		}
		List<Evidence> evidences = new ArrayList<>();
		for (JsonNode evidenceNode : evidenceNodes.values()) {
			JsonNode idNode = evidenceNode.get("reviewId");
			if (idNode == null || !idNode.isIntegralNumber() || !idNode.canConvertToLong()) {
				throw new Invalid("근거의 리뷰 id가 숫자가 아님");
			}
			long reviewId = idNode.longValue();
			Set<String> sentences = sentSentences.get(reviewId);
			if (sentences == null) {
				throw new Invalid("보내지 않은 리뷰를 근거로 씀");
			}
			String sentence = text(evidenceNode.get("sentence"), "근거 문장");
			String normalized = normalize(sentence);
			if (sentences.stream().map(ReviewResponseValidator::normalize).noneMatch(s -> s.contains(normalized))) {
				throw new Invalid("근거 문장이 그 리뷰에 없음");
			}
			evidences.add(new Evidence(reviewId, sentence));
		}
		return new Line(text, evidences);
	}

	/** 응답 앞뒤의 설명이나 코드 블록 표시는 무시하고 가장 바깥 { } 만 읽는다 */
	private static JsonNode parse(String response) {
		if (response == null) {
			throw new Invalid("빈 응답");
		}
		int start = response.indexOf('{');
		int end = response.lastIndexOf('}');
		if (start < 0 || end < start) {
			throw new Invalid("JSON이 아님");
		}
		try {
			return JSON.readTree(response.substring(start, end + 1));
		}
		catch (JacksonException e) {
			throw new Invalid("JSON이 아님");
		}
	}

	private static JsonNode array(JsonNode parent, String field) {
		JsonNode node = parent.get(field);
		if (node == null || !node.isArray()) {
			throw new Invalid(field + " 배열이 없음");
		}
		return node;
	}

	private static String text(JsonNode node, String name) {
		if (node == null || !node.isString() || node.stringValue().isBlank()) {
			throw new Invalid(name + "이(가) 비어 있음");
		}
		return node.stringValue().strip();
	}

	private static Sentiment sentiment(JsonNode node) {
		return code(Sentiment.class, node, "감성");
	}

	private static <E extends Enum<E>> E code(Class<E> type, JsonNode node, String name) {
		String value = text(node, name);
		try {
			return Enum.valueOf(type, value);
		}
		catch (IllegalArgumentException e) {
			throw new Invalid("알 수 없는 " + name + " 코드");
		}
	}

	/** 공백 차이(줄바꿈, 여러 칸)는 같은 문장으로 본다 */
	static String normalize(String text) {
		return text.replaceAll("\\s+", " ").strip();
	}
}
