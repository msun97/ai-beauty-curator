package com.aibeauty.api.global.ai;

/**
 * LLM 호출 실패. 메시지는 실패 사유로 저장되므로 키·리뷰 원문을 담지 않는다.
 *
 * @see #retryable()
 */
public class LlmException extends RuntimeException {

	private final boolean retryable;

	public LlmException(String message, boolean retryable) {
		super(message);
		this.retryable = retryable;
	}

	public LlmException(String message, boolean retryable, Throwable cause) {
		super(message, cause);
		this.retryable = retryable;
	}

	/** 다시 보내면 성공할 수 있는 실패인지 (타임아웃, 429, 5xx, 연결 오류). 400·인증 오류·비용 상한·AI 꺼짐은 false */
	public boolean retryable() {
		return retryable;
	}
}
