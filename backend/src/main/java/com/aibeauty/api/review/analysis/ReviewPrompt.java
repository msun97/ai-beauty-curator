package com.aibeauty.api.review.analysis;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * 리뷰 분석에 쓰는 프롬프트와 버전 (FR-REV-07). 버전은 분석 결과(review_analyses, product_review_summaries)에 함께 저장한다.
 * <p>
 * 같은 버전으로 다른 프롬프트의 결과가 섞이지 않도록, 프롬프트 파일을 고치면 새 파일과 새 버전을 만든다.
 */
public enum ReviewPrompt {

	/** 리뷰별 감성·주제·피부 고민 분석 */
	ANALYSIS("review-v1", "prompts/review-analysis-v1.txt"),
	/** 상품별 세 줄 요약 */
	SUMMARY("summary-v1", "prompts/review-summary-v1.txt");

	private final String version;
	private final String resource;
	private volatile String text;

	ReviewPrompt(String version, String resource) {
		this.version = version;
		this.resource = resource;
	}

	public String version() {
		return version;
	}

	String resource() {
		return resource;
	}

	/** system 메시지로 보낼 프롬프트. 줄바꿈은 체크아웃 환경과 관계없이 LF로 맞춘다 */
	public String text() {
		String loaded = text;
		if (loaded == null) {
			loaded = load(resource);
			text = loaded;
		}
		return loaded;
	}

	static String load(String resource) {
		try (InputStream in = ReviewPrompt.class.getClassLoader().getResourceAsStream(resource)) {
			if (in == null) {
				throw new IllegalStateException("프롬프트 파일이 없습니다: " + resource);
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n").strip();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
