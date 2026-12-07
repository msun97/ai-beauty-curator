package com.aibeauty.api.global.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.aibeauty.api.global.ai.LlmClient.LlmRequest;
import com.aibeauty.api.global.ai.LlmClient.LlmResponse;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 가짜 Gemini 서버(JDK HttpServer)로 요청 형식과 응답·오류 분류를 확인한다 */
class GeminiLlmClientTest {

	private static final LlmRequest REQUEST = new LlmRequest("시스템 프롬프트", "리뷰 묶음",
			Map.of("type", "object", "properties", Map.of("lines", Map.of("type", "array"))));

	private final JsonMapper json = JsonMapper.builder().build();
	private final AtomicReference<String> requestBody = new AtomicReference<>();
	private final AtomicReference<String> apiKeyHeader = new AtomicReference<>();
	private final AtomicReference<String> requestPath = new AtomicReference<>();

	private HttpServer server;
	private volatile int status;
	private volatile String responseBody;
	private volatile long delayMillis;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			requestPath.set(exchange.getRequestURI().getPath());
			apiKeyHeader.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
			requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			if (delayMillis > 0) {
				try {
					Thread.sleep(delayMillis);
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
			byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			exchange.sendResponseHeaders(status, bytes.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(bytes);
			}
		});
		server.start();
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
	}

	private GeminiLlmClient client(Duration timeout) {
		AiProperties properties = new AiProperties(AiProperties.Provider.GEMINI, null, "test-gemini-key",
				"gemini-3.6-flash", "low", timeout, 4000, 3, null, null, null);
		return new GeminiLlmClient(properties, "http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta");
	}

	private GeminiLlmClient client() {
		return client(Duration.ofSeconds(5));
	}

	private void respond(int status, String body) {
		this.status = status;
		this.responseBody = body;
	}

	@Test
	@DisplayName("system·user·JSON 스키마·생각 수준을 담아 보내고, 생각 부분을 뺀 텍스트와 토큰(생각 포함)·응답 모델을 돌려준다")
	void success() {
		respond(200, """
				{"candidates":[{"content":{"role":"model","parts":[
				  {"text":"생각 중","thought":true},{"text":"{\\"lines\\":"},{"text":"[]}"}]},
				  "finishReason":"STOP"}],
				 "usageMetadata":{"promptTokenCount":120,"candidatesTokenCount":30,"thoughtsTokenCount":12},
				 "modelVersion":"gemini-3.6-flash"}
				""");

		LlmResponse response = client().complete(REQUEST);

		assertThat(response.text()).isEqualTo("{\"lines\":[]}");
		assertThat(response.model()).isEqualTo("gemini-3.6-flash");
		assertThat(response.inputTokens()).isEqualTo(120);
		assertThat(response.outputTokens()).isEqualTo(42);

		assertThat(requestPath.get()).isEqualTo("/v1beta/models/gemini-3.6-flash:generateContent");
		assertThat(apiKeyHeader.get()).isEqualTo("test-gemini-key");
		JsonNode body = json.readTree(requestBody.get());
		assertThat(body.path("systemInstruction").path("parts").path(0).path("text").asString()).isEqualTo("시스템 프롬프트");
		assertThat(body.path("contents").path(0).path("role").asString()).isEqualTo("user");
		assertThat(body.path("contents").path(0).path("parts").path(0).path("text").asString()).isEqualTo("리뷰 묶음");
		JsonNode config = body.path("generationConfig");
		assertThat(config.path("responseMimeType").asString()).isEqualTo("application/json");
		assertThat(config.path("responseJsonSchema").path("type").asString()).isEqualTo("object");
		assertThat(config.path("maxOutputTokens").asInt()).isEqualTo(4000);
		assertThat(config.path("thinkingConfig").path("thinkingLevel").asString()).isEqualTo("LOW");
	}

	@Test
	@DisplayName("응답에 모델 이름이 없으면 설정한 모델을 남긴다")
	void modelFallback() {
		respond(200, """
				{"candidates":[{"content":{"parts":[{"text":"{}"}]},"finishReason":"STOP"}]}
				""");

		assertThat(client().complete(REQUEST).model()).isEqualTo("gemini-3.6-flash");
	}

	@Test
	@DisplayName("최대 토큰에서 끊기면 다시 보낼 수 있는 실패지만 장애는 아니다")
	void maxTokens() {
		respond(200, """
				{"candidates":[{"content":{"parts":[{"text":"{\\"lines\\":["}]},"finishReason":"MAX_TOKENS"}]}
				""");

		assertThatThrownBy(() -> client().complete(REQUEST)).isInstanceOfSatisfying(LlmException.class, e -> {
			assertThat(e.retryable()).isTrue();
			assertThat(e.serviceError()).isFalse();
			assertThat(e.unavailable()).isFalse();
		});
	}

	@Test
	@DisplayName("안전 필터로 막히거나 요청 자체가 막히면 다시 보내지 않는 거절이다")
	void blocked() {
		respond(200, """
				{"candidates":[{"content":{"parts":[]},"finishReason":"SAFETY"}]}
				""");
		assertThatThrownBy(() -> client().complete(REQUEST)).isInstanceOfSatisfying(LlmException.class, e -> {
			assertThat(e.getMessage()).contains("거절");
			assertThat(e.retryable()).isFalse();
		});

		respond(200, """
				{"promptFeedback":{"blockReason":"PROHIBITED_CONTENT"}}
				""");
		assertThatThrownBy(() -> client().complete(REQUEST)).isInstanceOfSatisfying(LlmException.class, e -> {
			assertThat(e.getMessage()).contains("거절");
			assertThat(e.retryable()).isFalse();
		});
	}

	@Test
	@DisplayName("429는 장애로 분류하고 오류 본문의 RetryInfo 대기 시간을 읽는다")
	void rateLimited() {
		respond(429, """
				{"error":{"code":429,"status":"RESOURCE_EXHAUSTED","details":[
				  {"@type":"type.googleapis.com/google.rpc.QuotaFailure"},
				  {"@type":"type.googleapis.com/google.rpc.RetryInfo","retryDelay":"17.5s"}]}}
				""");

		assertThatThrownBy(() -> client().complete(REQUEST)).isInstanceOfSatisfying(LlmException.class, e -> {
			assertThat(e.serviceError()).isTrue();
			assertThat(e.retryable()).isTrue();
			assertThat(e.retryAfter()).isEqualTo(Duration.ofMillis(17_500));
			assertThat(e.getMessage()).contains("429");
		});
	}

	@Test
	@DisplayName("5xx는 장애로 분류하고, 대기 정보가 없으면 기본 대기를 쓰게 null을 둔다")
	void serverError() {
		respond(503, """
				{"error":{"code":503,"status":"UNAVAILABLE"}}
				""");

		assertThatThrownBy(() -> client().complete(REQUEST)).isInstanceOfSatisfying(LlmException.class, e -> {
			assertThat(e.serviceError()).isTrue();
			assertThat(e.retryAfter()).isNull();
		});
	}

	@Test
	@DisplayName("키가 틀리거나 권한이 없으면 지금은 쓸 수 없는 상태로 분류하고, 그 밖의 400은 요청 오류다")
	void clientErrors() {
		respond(400, """
				{"error":{"code":400,"status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}
				""");
		assertThatThrownBy(() -> client().complete(REQUEST))
			.isInstanceOfSatisfying(LlmException.class, e -> assertThat(e.unavailable()).isTrue());

		respond(403, """
				{"error":{"code":403,"status":"PERMISSION_DENIED"}}
				""");
		assertThatThrownBy(() -> client().complete(REQUEST))
			.isInstanceOfSatisfying(LlmException.class, e -> assertThat(e.unavailable()).isTrue());

		respond(400, """
				{"error":{"code":400,"status":"INVALID_ARGUMENT","message":"schema"}}
				""");
		assertThatThrownBy(() -> client().complete(REQUEST)).isInstanceOfSatisfying(LlmException.class, e -> {
			assertThat(e.unavailable()).isFalse();
			assertThat(e.retryable()).isFalse();
			assertThat(e.getMessage()).doesNotContain("test-gemini-key");
		});
	}

	@Test
	@DisplayName("시간 초과는 장애로 분류한다")
	void timeout() {
		respond(200, "{}");
		delayMillis = 1_500;

		assertThatThrownBy(() -> client(Duration.ofMillis(300)).complete(REQUEST))
			.isInstanceOfSatisfying(LlmException.class, e -> assertThat(e.serviceError()).isTrue());
	}

	@Test
	@DisplayName("키 없이 gemini를 고르면 기동할 때 실패한다")
	void missingKey() {
		AiProperties properties = new AiProperties(AiProperties.Provider.GEMINI, null, " ", "gemini-3.6-flash", null,
				null, 0, 0, null, null, null);

		assertThatThrownBy(() -> new GeminiLlmClient(properties)).isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("GEMINI_API_KEY");
	}

	@Test
	@DisplayName("effort를 Gemini 생각 수준으로 옮긴다")
	void thinkingLevel() {
		assertThat(List.of("low", "medium", "high", "xhigh", "max", "MINIMAL", "모름").stream()
			.map(GeminiLlmClient::thinkingLevel)
			.toList()).containsExactly("LOW", "MEDIUM", "HIGH", "XHIGH", "XHIGH", "MINIMAL", "LOW");
	}
}
