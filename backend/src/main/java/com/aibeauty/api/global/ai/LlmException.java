package com.aibeauty.api.global.ai;

import java.time.Duration;

/**
 * LLM 호출 실패. 메시지는 실패 사유로 저장되므로 키·리뷰 원문을 담지 않는다.
 *
 * @see #retryable()
 * @see #unavailable()
 */
public class LlmException extends RuntimeException {

	private final boolean retryable;
	private final boolean unavailable;
	private final Duration retryAfter;

	public LlmException(String message, boolean retryable) {
		this(message, retryable, false, null, null);
	}

	public LlmException(String message, boolean retryable, Throwable cause) {
		this(message, retryable, false, null, cause);
	}

	/** @param retryAfter 서버가 알려준 대기 시간 (Retry-After). 없으면 null */
	public LlmException(String message, boolean retryable, Duration retryAfter, Throwable cause) {
		this(message, retryable, false, retryAfter, cause);
	}

	private LlmException(String message, boolean retryable, boolean unavailable, Duration retryAfter,
			Throwable cause) {
		super(message, cause);
		this.retryable = retryable;
		this.unavailable = unavailable;
		this.retryAfter = retryAfter;
	}

	/** 설정·계정 문제로 지금은 어떤 요청도 보낼 수 없음 (AI 꺼짐, 비용 상한, 인증 실패) */
	public static LlmException unavailable(String message, Throwable cause) {
		return new LlmException(message, false, true, null, cause);
	}

	/** 다시 보내면 성공할 수 있는 실패인지 (타임아웃, 429, 5xx, 연결 오류) */
	public boolean retryable() {
		return retryable;
	}

	/**
	 * 리뷰 탓이 아니라 AI를 쓸 수 없는 상태라서 실패했는지. 이때 분석 작업은 리뷰를 실패로 남기지 않고 대기 상태로 두어, 설정이 고쳐지면 다시 분석되게 한다.
	 */
	public boolean unavailable() {
		return unavailable;
	}

	/** 서버가 알려준 대기 시간 (429·503 등의 Retry-After). 없으면 null. {@link RetryBackoff}가 다음 시도 전 대기에 쓴다 */
	public Duration retryAfter() {
		return retryAfter;
	}
}
