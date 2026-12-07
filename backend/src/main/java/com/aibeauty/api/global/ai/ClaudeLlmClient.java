package com.aibeauty.api.global.ai;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.stream.Collectors;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.BadRequestException;
import com.anthropic.errors.InternalServerException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.beta.messages.BetaJsonOutputFormat;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.BetaTextBlock;
import com.anthropic.models.beta.messages.MessageCreateParams;

/**
 * Claude API 호출 (공식 Java SDK). 재시도는 {@link AiGateway}가 세므로 SDK 재시도는 끈다.
 * <p>
 * 안전 분류기가 요청을 거절하면 서버가 다른 모델로 다시 답하게 하는 fallback을 켠다 (beta). 그때 실제로 답한 모델이 응답에 담겨
 * 분석 결과와 비용 기록에 그 모델이 남는다.
 */
public class ClaudeLlmClient implements LlmClient {

	static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";

	private final AnthropicClient client;
	private final AiProperties properties;

	public ClaudeLlmClient(AiProperties properties) {
		if (!properties.hasApiKey()) {
			throw new IllegalStateException("app.ai.provider=claude에는 ANTHROPIC_API_KEY가 필요합니다.");
		}
		this.properties = properties;
		this.client = AnthropicOkHttpClient.builder()
			.apiKey(properties.apiKey())
			.timeout(properties.timeout())
			.maxRetries(0)
			.build();
	}

	@Override
	public LlmResponse complete(LlmRequest request) {
		MessageCreateParams params = MessageCreateParams.builder()
			.model(properties.model())
			.maxTokens(properties.maxTokens())
			.system(request.system())
			.addUserMessage(request.user())
			.outputConfig(BetaOutputConfig.builder()
				.effort(BetaOutputConfig.Effort.of(properties.effort()))
				.format(BetaJsonOutputFormat.builder()
					.schema(BetaJsonOutputFormat.Schema.builder()
						.putAllAdditionalProperties(request.jsonSchema()
							.entrySet()
							.stream()
							.collect(Collectors.toMap(e -> e.getKey(), e -> JsonValue.from(e.getValue()))))
						.build())
					.build())
				.build())
			.addBeta(FALLBACK_BETA)
			.fallbacksDefault()
			.build();

		BetaMessage message = send(params);
		BetaStopReason stopReason = message.stopReason().orElse(null);
		if (BetaStopReason.REFUSAL.equals(stopReason)) {
			throw new LlmException("AI가 분석을 거절함", false);
		}
		String text = message.content()
			.stream()
			.flatMap(block -> block.text().stream())
			.map(BetaTextBlock::text)
			.collect(Collectors.joining());
		if (BetaStopReason.MAX_TOKENS.equals(stopReason)) {
			throw new LlmException("응답이 최대 토큰에서 끊김", true);
		}
		return new LlmResponse(text, message.model().asString(), message.usage().inputTokens(),
				message.usage().outputTokens());
	}

	private BetaMessage send(MessageCreateParams params) {
		try {
			return client.beta().messages().create(params);
		}
		catch (UnauthorizedException | PermissionDeniedException e) {
			throw LlmException.unavailable("AI API 인증 실패 (" + e.statusCode() + ")", e);
		}
		catch (BadRequestException e) {
			throw new LlmException("AI API 요청 오류 (400)", false, e);
		}
		catch (RateLimitException e) {
			throw LlmException.serviceError("AI API 호출 한도 초과 (429)", retryAfter(e), e);
		}
		catch (InternalServerException e) {
			throw LlmException.serviceError("AI API 서버 오류 (" + e.statusCode() + ")", retryAfter(e), e);
		}
		catch (AnthropicServiceException e) {
			int status = e.statusCode();
			boolean retryable = status == 408 || status == 409 || status == 429 || status >= 500;
			String message = "AI API 오류 (" + status + ")";
			throw retryable ? LlmException.serviceError(message, retryAfter(e), e) : new LlmException(message, false, e);
		}
		catch (AnthropicIoException e) {
			throw LlmException.serviceError("AI API 연결 오류 또는 시간 초과", null, e);
		}
		catch (AnthropicException e) {
			throw new LlmException("AI API 호출 실패", true, e);
		}
	}

	private static Duration retryAfter(AnthropicServiceException e) {
		return parseRetryAfter(e.headers().values("retry-after"), Instant.now());
	}

	/**
	 * Retry-After 헤더 값 (초 또는 HTTP 날짜). 읽을 수 없거나 이미 지난 시각이면 null이다 (기본 대기 시간을 쓴다).
	 */
	static Duration parseRetryAfter(List<String> values, Instant now) {
		if (values == null || values.isEmpty() || values.getFirst() == null) {
			return null;
		}
		String value = values.getFirst().strip();
		try {
			long seconds = Long.parseLong(value);
			return seconds > 0 ? Duration.ofSeconds(seconds) : null;
		}
		catch (NumberFormatException ignored) {
			// HTTP 날짜 형식일 수 있다
		}
		try {
			Duration until = Duration.between(now,
					ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant());
			return until.isNegative() || until.isZero() ? null : until;
		}
		catch (DateTimeParseException e) {
			return null;
		}
	}
}
