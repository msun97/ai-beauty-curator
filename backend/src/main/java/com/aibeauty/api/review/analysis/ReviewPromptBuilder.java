package com.aibeauty.api.review.analysis;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 가린 리뷰로 LLM에 보낼 메시지를 만든다. 실제로 보낸 텍스트를 함께 돌려줘, 응답의 근거 문장을 그 텍스트와 대조할 수 있게 한다.
 * <p>
 * 리뷰 본문의 &lt; &gt;는 전각 문자로 바꿔, 본문이 &lt;/review&gt; 구분자를 흉내 내 다른 리뷰나 지시처럼 보이지 않게 한다.
 */
public final class ReviewPromptBuilder {

	/** 리뷰별 분석을 한 번에 보내는 최대 건수 */
	public static final int MAX_ANALYSIS_BATCH = 20;
	/** 세 줄 요약을 만드는 최소 분석 리뷰 수 */
	public static final int MIN_SUMMARY_REVIEWS = 3;
	/** 세 줄 요약에 넣는 최대 리뷰 수 (최근 분석 리뷰부터) */
	public static final int MAX_SUMMARY_REVIEWS = 100;

	private ReviewPromptBuilder() {
	}

	/** @param maskedText {@link ReviewMasker}로 가린 본문 */
	public record ReviewInput(long reviewId, String maskedText) {
	}

	/** 요약 입력: 리뷰 하나와 그 리뷰의 분석 근거 문장들 */
	public record SummaryInput(long reviewId, List<ReviewAnalysisResult.TopicMention> mentions) {

		public SummaryInput {
			mentions = List.copyOf(mentions);
		}
	}

	public record Messages(String promptVersion, String system, String user) {
	}

	/** @param sentTexts 리뷰 id별로 실제 보낸 본문 */
	public record AnalysisRequest(Messages messages, Map<Long, String> sentTexts) {
	}

	/** @param sentSentences 리뷰 id별로 실제 보낸 근거 문장 */
	public record SummaryRequest(Messages messages, Map<Long, Set<String>> sentSentences) {
	}

	public static AnalysisRequest analysis(List<ReviewInput> reviews) {
		if (reviews.isEmpty() || reviews.size() > MAX_ANALYSIS_BATCH) {
			throw new IllegalArgumentException("한 번에 분석할 리뷰는 1~" + MAX_ANALYSIS_BATCH + "건입니다: " + reviews.size());
		}
		Map<Long, String> sent = new LinkedHashMap<>();
		StringBuilder user = new StringBuilder("다음 리뷰를 분석하세요.\n");
		for (ReviewInput review : reviews) {
			String text = neutralize(review.maskedText()).strip();
			if (sent.putIfAbsent(review.reviewId(), text) != null) {
				throw new IllegalArgumentException("같은 리뷰가 두 번 들어 있습니다: " + review.reviewId());
			}
			user.append("\n<review id=\"").append(review.reviewId()).append("\">\n").append(text).append("\n</review>\n");
		}
		return new AnalysisRequest(messages(ReviewPrompt.ANALYSIS, user), Map.copyOf(sent));
	}

	public static SummaryRequest summary(List<SummaryInput> reviews) {
		if (reviews.size() < MIN_SUMMARY_REVIEWS || reviews.size() > MAX_SUMMARY_REVIEWS) {
			throw new IllegalArgumentException(
					"요약할 리뷰는 " + MIN_SUMMARY_REVIEWS + "~" + MAX_SUMMARY_REVIEWS + "건입니다: " + reviews.size());
		}
		Map<Long, Set<String>> sent = new LinkedHashMap<>();
		StringBuilder user = new StringBuilder("다음 리뷰 근거 문장으로 세 줄 요약을 만드세요.\n");
		for (SummaryInput review : reviews) {
			Set<String> sentences = new LinkedHashSet<>();
			StringBuilder block = new StringBuilder();
			for (ReviewAnalysisResult.TopicMention mention : review.mentions()) {
				// 한 줄에 한 문장: 근거 문장 안의 줄바꿈은 공백으로
				String sentence = neutralize(mention.evidence()).replaceAll("\\s*\\R\\s*", " ").strip();
				if (!sentence.isEmpty() && sentences.add(sentence)) {
					block.append('[')
						.append(mention.topic().label())
						.append('/')
						.append(mention.sentiment().label())
						.append("] ")
						.append(sentence)
						.append('\n');
				}
			}
			if (sentences.isEmpty()) {
				continue;
			}
			if (sent.putIfAbsent(review.reviewId(), Set.copyOf(sentences)) != null) {
				throw new IllegalArgumentException("같은 리뷰가 두 번 들어 있습니다: " + review.reviewId());
			}
			user.append("\n<review id=\"").append(review.reviewId()).append("\">\n").append(block).append("</review>\n");
		}
		if (sent.size() < MIN_SUMMARY_REVIEWS) {
			throw new IllegalArgumentException("근거 문장이 있는 리뷰가 " + MIN_SUMMARY_REVIEWS + "건보다 적습니다: " + sent.size());
		}
		return new SummaryRequest(messages(ReviewPrompt.SUMMARY, user), Map.copyOf(sent));
	}

	private static Messages messages(ReviewPrompt prompt, StringBuilder user) {
		return new Messages(prompt.version(), prompt.text(), user.toString().strip());
	}

	static String neutralize(String text) {
		return text.replace('<', '＜').replace('>', '＞');
	}
}
