package com.aibeauty.api.global.ai;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.aibeauty.api.global.ai.LlmClient.LlmRequest;

class AiGatewayDisabledTest {

	@Test
	@DisplayName("AI가 꺼져 있으면 호출도 기록도 하지 않고 실패로 돌린다")
	void disabled() {
		LlmClient client = mock(LlmClient.class);
		JdbcTemplate jdbc = mock(JdbcTemplate.class);
		AiProperties properties = new AiProperties(AiProperties.Provider.DISABLED, null, null, null, null, null, 0, 0,
				null, null, null);
		AiGateway gateway = new AiGateway(client, properties, jdbc, Clock.systemUTC());

		assertThatThrownBy(() -> gateway.call(AiGateway.JobType.REVIEW_ANALYSIS,
				new LlmRequest("s", "u", Map.of()))).isInstanceOf(LlmException.class).hasMessageContaining("꺼져");
		verifyNoInteractions(client, jdbc);
	}
}
