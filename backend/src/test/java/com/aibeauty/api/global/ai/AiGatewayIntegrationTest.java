package com.aibeauty.api.global.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.global.ai.AiGateway.JobType;
import com.aibeauty.api.global.ai.LlmClient.LlmRequest;
import com.aibeauty.api.global.ai.LlmClient.LlmResponse;
import com.aibeauty.api.global.mail.AuthMailSender;

/** 실제 AI는 부르지 않는다. LlmClient는 목(mock)이다 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = { "app.ai.provider=claude", "app.ai.api-key=test-not-a-real-key",
		"app.ai.monthly-budget-usd=1" })
class AiGatewayIntegrationTest {

	private static final LlmRequest REQUEST = new LlmRequest("system", "user", Map.of("type", "object"));

	@Autowired
	AiGateway gateway;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	LlmClient client;

	@MockitoBean
	AuthMailSender mailSender;

	@BeforeEach
	void clearUsage() {
		jdbc.update("DELETE FROM ai_usage_logs");
	}

	@Test
	@DisplayName("성공한 호출은 실제 응답한 모델·토큰·비용을 SUCCESS로 기록한다")
	void recordsSuccess() {
		when(client.complete(REQUEST)).thenReturn(new LlmResponse("{}", "claude-opus-5-5", 1_000, 500));

		gateway.call(JobType.REVIEW_ANALYSIS, REQUEST);

		Map<String, Object> row = jdbc.queryForMap("SELECT * FROM ai_usage_logs");
		assertThat(row).containsEntry("job_type", "REVIEW_ANALYSIS")
			.containsEntry("model_name", "claude-opus-5-5")
			.containsEntry("input_tokens", 1_000)
			.containsEntry("output_tokens", 500)
			.containsEntry("status", "SUCCESS");
		// 1000 × $4/1M + 500 × $20/1M
		assertThat((BigDecimal) row.get("cost_usd")).isEqualByComparingTo("0.014");
	}

	@Test
	@DisplayName("실패한 호출은 FAILED로 기록하고 실패를 그대로 전한다")
	void recordsFailure() {
		when(client.complete(REQUEST)).thenThrow(new LlmException("AI API 서버 오류 (500)", true));

		assertThatThrownBy(() -> gateway.call(JobType.SUMMARY, REQUEST)).isInstanceOf(LlmException.class)
			.satisfies(e -> assertThat(((LlmException) e).retryable()).isTrue());

		assertThat(jdbc.queryForObject("SELECT status FROM ai_usage_logs WHERE job_type = 'SUMMARY'", String.class))
			.isEqualTo("FAILED");
	}

	@Test
	@DisplayName("이번 달 비용이 상한에 닿으면 호출하지 않고, 다시 해도 소용없는 실패로 돌린다")
	void budgetExceeded() {
		jdbc.update("INSERT INTO ai_usage_logs (job_type, model_name, cost_usd, status, created_at) "
				+ "VALUES ('REVIEW_ANALYSIS', 'claude-opus-5-5', 1.0, 'SUCCESS', ?)", Timestamp.from(Instant.now()));

		assertThatThrownBy(() -> gateway.call(JobType.REVIEW_ANALYSIS, REQUEST)).isInstanceOf(LlmException.class)
			.hasMessageContaining("상한")
			.satisfies(e -> assertThat(((LlmException) e).retryable()).isFalse());
		verify(client, never()).complete(any());
	}

	@Test
	@DisplayName("지난달 비용은 이번 달 상한에 넣지 않는다")
	void lastMonthNotCounted() {
		jdbc.update("INSERT INTO ai_usage_logs (job_type, model_name, cost_usd, status, created_at) "
				+ "VALUES ('REVIEW_ANALYSIS', 'claude-opus-5-5', 5.0, 'SUCCESS', now() - interval '40 days')");
		when(client.complete(REQUEST)).thenReturn(new LlmResponse("{}", "claude-opus-5-5", 10, 10));

		gateway.call(JobType.REVIEW_ANALYSIS, REQUEST);

		verify(client).complete(REQUEST);
	}

	@Test
	@DisplayName("가격표에 없는 모델이 답하면 가장 비싼 가격으로 계산한다")
	void unknownModelPricedHighest() {
		assertThat(gateway.cost("some-other-model", 1_000_000, 1_000_000)).isEqualByComparingTo("30");
		assertThat(gateway.cost("claude-opus-4-8", 1_000_000, 0)).isEqualByComparingTo("5");
	}
}
