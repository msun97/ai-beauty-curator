package com.aibeauty.api.review.analysis;

/**
 * 리뷰 분석 주제 (FR-REV-02). 코드는 DB CHECK 제약(review_analysis_topics, product_review_stats)과 같아야 한다.
 * 이름은 프롬프트(resources/prompts)에도 그대로 적혀 있어, 바꾸면 프롬프트 버전도 올린다.
 */
public enum ReviewTopic {

	MOISTURE("보습"), TEXTURE("발림성"), SCENT("향"), FEEL("사용감"), PRICE("가격"), LASTING("지속력");

	private final String label;

	ReviewTopic(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
