package com.aibeauty.api.global.ai;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 리뷰 분석 AI 호출 설정 (app.ai). 사용자 요청 처리 중에는 쓰지 않고, 분석 작업에서만 쓴다 (NFR-PERF-04).
 *
 * @param provider claude(실제 호출) | gemini(로컬 무료 등급 검수용, {@link GeminiLlmClient}) | disabled(호출하지 않음). 로컬·테스트 기본값은 disabled라 키가 있어도 실수로 호출하지 않는다
 * @param apiKey Claude API 키 (ANTHROPIC_API_KEY). 저장소에 올리지 않고 환경 변수나 backend/.env.local로 넣는다. 로그와 예외 메시지에 남기지 않는다
 * @param geminiApiKey Gemini API 키 (GEMINI_API_KEY). provider=gemini일 때만 쓴다. 다루는 규칙은 apiKey와 같다
 * @param model 호출할 모델 ID (provider에 맞는 모델)
 * @param effort 응답 깊이 (low | medium | high | xhigh | max). 분류·요약이라 low로 시작한다
 * @param timeout 호출 하나의 제한 시간
 * @param maxTokens 응답 최대 토큰
 * @param maxAttempts 작업 하나의 최대 시도 횟수 (첫 시도 포함, FR-REV-05의 재시도 2회 = 3)
 * @param retryDelays 일시적 오류 뒤 다시 보내기 전 대기 시간 (실패한 시도 순서대로, 모자라면 마지막 값). {@link RetryBackoff} 참고
 * @param monthlyBudgetUsd 월 AI 호출 비용 상한 (USD, 서비스 시간대 기준 달). 넘으면 새 호출을 하지 않는다 (NFR-AI-04)
 * @param prices 모델별 100만 토큰당 가격 (USD). 응답한 모델이 목록에 없으면 가장 비싼 가격으로 계산한다
 */
@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(
		Provider provider,
		String apiKey,
		String geminiApiKey,
		String model,
		String effort,
		Duration timeout,
		int maxTokens,
		int maxAttempts,
		List<Duration> retryDelays,
		BigDecimal monthlyBudgetUsd,
		Map<String, Price> prices) {

	public enum Provider {
		CLAUDE, GEMINI, DISABLED
	}

	/** 100만 토큰당 가격 (USD) */
	public record Price(BigDecimal input, BigDecimal output) {
	}

	public AiProperties {
		if (provider == null) {
			provider = Provider.DISABLED;
		}
		if (model == null || model.isBlank()) {
			model = "claude-opus-5-5";
		}
		if (effort == null || effort.isBlank()) {
			effort = "low";
		}
		if (timeout == null) {
			timeout = Duration.ofSeconds(120);
		}
		if (maxTokens <= 0) {
			maxTokens = 16_000;
		}
		if (maxAttempts <= 0) {
			maxAttempts = 3;
		}
		retryDelays = retryDelays == null ? List.of(Duration.ofSeconds(2), Duration.ofSeconds(8))
				: List.copyOf(retryDelays);
		if (monthlyBudgetUsd == null) {
			monthlyBudgetUsd = new BigDecimal("20");
		}
		prices = prices == null ? Map.of() : Map.copyOf(prices);
	}

	public boolean hasApiKey() {
		return apiKey != null && !apiKey.isBlank();
	}

	public boolean hasGeminiApiKey() {
		return geminiApiKey != null && !geminiApiKey.isBlank();
	}
}
