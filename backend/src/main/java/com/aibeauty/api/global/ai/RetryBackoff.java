package com.aibeauty.api.global.ai;

import java.time.Duration;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * AI 호출 재시도 사이의 대기 (FR-REV-05). 429·5xx·시간 초과 직후 바로 다시 보내면 같은 이유로 또 실패하기 쉬워, 잠시 기다린 뒤 보낸다.
 * <p>
 * 대기 시간은 실패한 시도 순서대로 {@link AiProperties#retryDelays()}에서 고르고(목록보다 많으면 마지막 값), 서버가 Retry-After를 주면 둘 중 긴
 * 쪽을 쓴다. 어느 쪽이든 {@link #MAX_DELAY}를 넘기지 않는다 (AI 작업 스레드를 오래 붙잡지 않게).
 * <p>
 * 응답은 왔지만 검사에 실패해 다시 보낼 때는 기다리지 않는다. 부르는 쪽이 일시적 오류일 때만 부른다.
 */
@Component
public class RetryBackoff {

	static final Duration MAX_DELAY = Duration.ofSeconds(60);

	/** 테스트에서 실제로 기다리지 않게 바꿔 끼운다 */
	interface Sleeper {

		void sleep(Duration duration) throws InterruptedException;
	}

	private final List<Duration> delays;
	private final Sleeper sleeper;

	@Autowired
	public RetryBackoff(AiProperties properties) {
		this(properties.retryDelays(), Thread::sleep);
	}

	RetryBackoff(List<Duration> delays, Sleeper sleeper) {
		this.delays = List.copyOf(delays);
		this.sleeper = sleeper;
	}

	/**
	 * @param failedAttempt 방금 실패한 시도 순서 (1부터)
	 * @param retryAfter 서버가 알려준 대기 시간 (없으면 null)
	 */
	public Duration delay(int failedAttempt, Duration retryAfter) {
		Duration base = delays.isEmpty() ? Duration.ZERO
				: delays.get(Math.min(Math.max(failedAttempt, 1), delays.size()) - 1);
		Duration chosen = retryAfter != null && retryAfter.compareTo(base) > 0 ? retryAfter : base;
		return chosen.compareTo(MAX_DELAY) > 0 ? MAX_DELAY : chosen;
	}

	/**
	 * 다음 시도 전에 기다린다.
	 *
	 * @throws LlmException 기다리는 중 스레드가 중단됨 (서버 종료 등). 다시 해도 소용없고 리뷰 탓도 아니므로 unavailable로 알려, 남은 리뷰를 대기로 둔다
	 */
	public void pause(int failedAttempt, Duration retryAfter) {
		Duration duration = delay(failedAttempt, retryAfter);
		if (duration.isZero() || duration.isNegative()) {
			return;
		}
		try {
			sleeper.sleep(duration);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw LlmException.unavailable("재시도 대기 중 작업이 중단됨", e);
		}
	}
}
