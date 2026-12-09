package com.aibeauty.api.review.analysis;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 리뷰 분석에 쓰는 프롬프트와 버전 (FR-REV-07). 버전은 분석 결과(review_analyses, product_review_summaries)에 함께 저장한다.
 * <p>
 * 같은 버전으로 다른 프롬프트의 결과가 섞이지 않도록, 프롬프트 파일을 고치면 새 파일과 새 버전을 만든다. 기존 파일을 고치면
 * 내용 해시가 달라져 테스트와 실행 모두 실패한다 (같은 리뷰를 같은 버전으로 다시 분석하지 않는 규칙의 전제).
 */
public enum ReviewPrompt {

	/** 리뷰별 감성·주제·피부 고민 분석 */
	ANALYSIS("review-v1", "prompts/review-analysis-v1.txt",
			"cc7e4f9d3a1af09770f4906908fdcdcfd2d8c3ee50e62cce8764eeaaf872029e"),
	/** 상품별 세 줄 요약 */
	SUMMARY("summary-v1", "prompts/review-summary-v1.txt",
			"89b7a7928fe128f4c5b290ffea6c069428ba13b3027daa6033f1e01c49a4f362");

	private final String version;
	private final String resource;
	/** 이 버전으로 확정한 프롬프트 내용의 SHA-256. 파일만 고치고 버전을 올리지 않으면 읽을 때 실패한다 */
	private final String sha256;
	private volatile String text;

	ReviewPrompt(String version, String resource, String sha256) {
		this.version = version;
		this.resource = resource;
		this.sha256 = sha256;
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
			if (!sha256.equals(sha256(loaded))) {
				throw new IllegalStateException("프롬프트 " + version + "의 내용이 바뀌었습니다. 새 파일과 새 버전을 만드세요: " + resource);
			}
			text = loaded;
		}
		return loaded;
	}

	static String sha256(String text) {
		try {
			return HexFormat.of()
				.formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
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
