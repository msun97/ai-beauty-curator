package com.aibeauty.api.review.analysis;

/** 감성 (FR-REV-02). 코드는 DB CHECK 제약(review_analyses 등)과 같아야 한다. */
public enum Sentiment {

	POSITIVE("긍정"), NEUTRAL("중립"), NEGATIVE("부정");

	private final String label;

	Sentiment(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
