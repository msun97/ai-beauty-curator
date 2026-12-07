package com.aibeauty.api.global.ai;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gemini API 호출 (REST generateContent). 로컬에서 무료 등급으로 분석 파이프라인과 품질 검수를 돌리기 위한 대안이다.
 * <p>
 * 무료 등급은 보낸 내용이 구글 제품 개선과 사람 검토에 쓰일 수 있어, 실제 사용자 데이터가 오가는 운영에서는 쓰지 않는다 (docs/ERD.md 5장).
 * 재시도는 {@link AiGateway}를 부르는 분석 작업이 세므로 여기서는 한 번만 보낸다.
 */
public class GeminiLlmClient implements LlmClient {

	static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";

	/** 내용 때문에 막힌 응답 (다시 보내도 같은 결과일 가능성이 높아 재시도하지 않는다) */
	private static final Set<String> BLOCKED_FINISH_REASONS = Set.of("SAFETY", "RECITATION", "LANGUAGE", "BLOCKLIST",
			"PROHIBITED_CONTENT", "SPII", "OTHER");

	private final AiProperties properties;
	private final URI endpoint;
	private final HttpClient http;
	private final JsonMapper json = JsonMapper.builder().build();

	public GeminiLlmClient(AiProperties properties) {
		this(properties, DEFAULT_BASE_URL);
	}

	GeminiLlmClient(AiProperties properties, String baseUrl) {
		if (!properties.hasGeminiApiKey()) {
			throw new IllegalStateException("app.ai.provider=gemini에는 GEMINI_API_KEY가 필요합니다.");
		}
		this.properties = properties;
		this.endpoint = URI.create(baseUrl + "/models/" + properties.model() + ":generateContent");
		this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	}

	@Override
	public LlmResponse complete(LlmRequest request) {
		HttpResponse<String> response = send(HttpRequest.newBuilder(endpoint)
			.timeout(properties.timeout())
			.header("Content-Type", "application/json")
			.header("x-goog-api-key", properties.geminiApiKey())
			.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body(request)), StandardCharsets.UTF_8))
			.build());
		if (response.statusCode() != 200) {
			throw error(response.statusCode(), response.body(),
					response.headers().allValues("retry-after"));
		}
		return parse(response.body());
	}

	private Map<String, Object> body(LlmRequest request) {
		return Map.of("systemInstruction", Map.of("parts", List.of(Map.of("text", request.system()))), "contents",
				List.of(Map.of("role", "user", "parts", List.of(Map.of("text", request.user())))), "generationConfig",
				Map.of("responseMimeType", "application/json", "responseJsonSchema", request.jsonSchema(),
						"maxOutputTokens", properties.maxTokens(), "thinkingConfig",
						Map.of("thinkingLevel", thinkingLevel(properties.effort()))));
	}

	/** app.ai.effort(low|medium|high|xhigh|max)를 Gemini 3의 thinkingLevel로 옮긴다 */
	static String thinkingLevel(String effort) {
		String level = effort.strip().toUpperCase(Locale.ROOT);
		return switch (level) {
			case "MINIMAL", "LOW", "MEDIUM", "HIGH", "XHIGH" -> level;
			case "MAX" -> "XHIGH";
			default -> "LOW";
		};
	}

	private HttpResponse<String> send(HttpRequest request) {
		try {
			return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
		}
		catch (IOException e) { // HttpTimeoutException 포함
			throw LlmException.serviceError("AI API 연결 오류 또는 시간 초과", null, e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw LlmException.serviceError("AI API 호출이 중단됨", null, e);
		}
	}

	/** 실패 응답을 분석 작업이 쓰는 분류로 바꾼다. 메시지에는 키나 응답 본문을 넣지 않는다 */
	LlmException error(int status, String body, List<String> retryAfterHeader) {
		if (status == 401 || status == 403 || (status == 400 && body != null && body.contains("API_KEY_INVALID"))) {
			return LlmException.unavailable("AI API 인증 실패 (" + status + ")", null);
		}
		if (status == 408 || status == 409 || status == 429 || status >= 500) {
			String message = status == 429 ? "AI API 호출 한도 초과 (429)" : "AI API 서버 오류 (" + status + ")";
			return LlmException.serviceError(message, retryAfter(body, retryAfterHeader), null);
		}
		return new LlmException("AI API 요청 오류 (" + status + ")", false);
	}

	/** Retry-After 헤더, 없으면 오류 본문의 RetryInfo.retryDelay ("17s") */
	Duration retryAfter(String body, List<String> retryAfterHeader) {
		Duration header = ClaudeLlmClient.parseRetryAfter(retryAfterHeader, Instant.now());
		if (header != null) {
			return header;
		}
		try {
			for (JsonNode detail : json.readTree(body).path("error").path("details")) {
				String type = detail.path("@type").asString("");
				String delay = detail.path("retryDelay").asString("");
				if (type.endsWith("RetryInfo") && delay.endsWith("s")) {
					long millis = new BigDecimal(delay.substring(0, delay.length() - 1)).movePointRight(3).longValue();
					return millis > 0 ? Duration.ofMillis(millis) : null;
				}
			}
		}
		catch (JacksonException | ArithmeticException | IllegalArgumentException e) {
			return null;
		}
		return null;
	}

	LlmResponse parse(String body) {
		JsonNode root;
		try {
			root = json.readTree(body);
		}
		catch (JacksonException e) {
			throw new LlmException("AI API 응답을 읽을 수 없음", true, e);
		}
		if (!root.path("promptFeedback").path("blockReason").isMissingNode()) {
			throw new LlmException("AI가 분석을 거절함", false);
		}
		JsonNode candidate = root.path("candidates").path(0);
		if (candidate.isMissingNode()) {
			throw new LlmException("AI 응답에 결과가 없음", false);
		}
		String finishReason = candidate.path("finishReason").asString("");
		if (BLOCKED_FINISH_REASONS.contains(finishReason)) {
			throw new LlmException("AI가 분석을 거절함 (" + finishReason + ")", false);
		}
		if ("MAX_TOKENS".equals(finishReason)) {
			throw new LlmException("응답이 최대 토큰에서 끊김", true);
		}
		StringBuilder text = new StringBuilder();
		for (JsonNode part : candidate.path("content").path("parts")) {
			if (!part.path("thought").asBoolean(false)) {
				text.append(part.path("text").asString(""));
			}
		}
		JsonNode usage = root.path("usageMetadata");
		long inputTokens = usage.path("promptTokenCount").asLong(0);
		// 생각 토큰도 출력 토큰으로 과금된다
		long outputTokens = usage.path("candidatesTokenCount").asLong(0) + usage.path("thoughtsTokenCount").asLong(0);
		String model = root.path("modelVersion").asString("");
		return new LlmResponse(text.toString(), model.isBlank() ? properties.model() : model, inputTokens, outputTokens);
	}
}
