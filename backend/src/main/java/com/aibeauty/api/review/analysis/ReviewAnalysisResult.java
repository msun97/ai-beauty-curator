package com.aibeauty.api.review.analysis;

import java.util.List;

/**
 * 리뷰 한 건의 분석 결과. 응답 검사를 통과한 것만 만들어진다 (NFR-AI-01).
 *
 * @param reviewId 분석한 리뷰
 * @param sentiment 리뷰 전체 감성
 * @param topics 리뷰가 다룬 주제와 근거 문장 (주제마다 한 번)
 * @param concerns 리뷰가 언급한 피부 고민 (skin_concerns.code)
 */
public record ReviewAnalysisResult(long reviewId, Sentiment sentiment, List<TopicMention> topics,
		List<ConcernMention> concerns) {

	public ReviewAnalysisResult {
		topics = List.copyOf(topics);
		concerns = List.copyOf(concerns);
	}

	/** @param evidence 보낸 리뷰 본문에 그대로 들어 있는 문장 */
	public record TopicMention(ReviewTopic topic, Sentiment sentiment, String evidence) {
	}

	public record ConcernMention(String concernCode, Sentiment sentiment) {
	}
}
