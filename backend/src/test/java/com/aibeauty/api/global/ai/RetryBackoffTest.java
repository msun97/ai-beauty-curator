package com.aibeauty.api.global.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RetryBackoffTest {

	private final List<Duration> slept = new ArrayList<>();
	private final RetryBackoff backoff = new RetryBackoff(List.of(Duration.ofSeconds(2), Duration.ofSeconds(8)),
			slept::add);

	@AfterEach
	void clearInterrupt() {
		Thread.interrupted();
	}

	@Test
	@DisplayName("실패한 시도 순서대로 대기 시간을 고르고, 목록보다 많으면 마지막 값을 쓴다")
	void delayByAttempt() {
		assertThat(backoff.delay(1, null)).isEqualTo(Duration.ofSeconds(2));
		assertThat(backoff.delay(2, null)).isEqualTo(Duration.ofSeconds(8));
		assertThat(backoff.delay(5, null)).isEqualTo(Duration.ofSeconds(8));
	}

	@Test
	@DisplayName("Retry-After가 더 길면 그 값을, 짧으면 기본 대기 시간을 쓴다")
	void retryAfterWhenLonger() {
		assertThat(backoff.delay(1, Duration.ofSeconds(30))).isEqualTo(Duration.ofSeconds(30));
		assertThat(backoff.delay(2, Duration.ofSeconds(1))).isEqualTo(Duration.ofSeconds(8));
	}

	@Test
	@DisplayName("대기 시간은 60초를 넘지 않는다")
	void capped() {
		assertThat(backoff.delay(1, Duration.ofMinutes(10))).isEqualTo(RetryBackoff.MAX_DELAY);
	}

	@Test
	@DisplayName("pause는 계산한 시간만큼 기다리고, 대기 시간이 0이면 기다리지 않는다")
	void pauseSleeps() {
		backoff.pause(1, null);
		new RetryBackoff(List.of(Duration.ZERO), slept::add).pause(1, null);

		assertThat(slept).containsExactly(Duration.ofSeconds(2));
	}

	@Test
	@DisplayName("기다리는 중 중단되면 unavailable 실패로 알리고 중단 표시를 남긴다")
	void interrupted() {
		RetryBackoff interrupted = new RetryBackoff(List.of(Duration.ofSeconds(2)), d -> {
			throw new InterruptedException();
		});

		assertThatThrownBy(() -> interrupted.pause(1, null)).isInstanceOfSatisfying(LlmException.class,
				e -> assertThat(e.unavailable()).isTrue());
		assertThat(Thread.currentThread().isInterrupted()).isTrue();
	}
}
