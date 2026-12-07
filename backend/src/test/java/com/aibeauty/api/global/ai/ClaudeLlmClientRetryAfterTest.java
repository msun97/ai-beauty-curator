package com.aibeauty.api.global.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ClaudeLlmClientRetryAfterTest {

	private static final Instant NOW = Instant.parse("2026-12-07T03:00:00Z");

	@Test
	@DisplayName("초 단위 값을 읽는다")
	void seconds() {
		assertThat(ClaudeLlmClient.parseRetryAfter(List.of("15"), NOW)).isEqualTo(Duration.ofSeconds(15));
	}

	@Test
	@DisplayName("HTTP 날짜면 지금부터 그 시각까지를 돌려준다")
	void httpDate() {
		assertThat(ClaudeLlmClient.parseRetryAfter(List.of("Mon, 07 Dec 2026 03:00:30 GMT"), NOW))
			.isEqualTo(Duration.ofSeconds(30));
	}

	@Test
	@DisplayName("없거나, 읽을 수 없거나, 0 이하이거나, 이미 지난 시각이면 null")
	void ignored() {
		assertThat(ClaudeLlmClient.parseRetryAfter(List.of(), NOW)).isNull();
		assertThat(ClaudeLlmClient.parseRetryAfter(List.of("곧"), NOW)).isNull();
		assertThat(ClaudeLlmClient.parseRetryAfter(List.of("0"), NOW)).isNull();
		assertThat(ClaudeLlmClient.parseRetryAfter(List.of("Mon, 07 Dec 2026 02:59:00 GMT"), NOW)).isNull();
	}
}
