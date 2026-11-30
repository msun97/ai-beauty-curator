package com.aibeauty.api.compat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.compat.application.ScoringRuleReader;
import com.aibeauty.api.compat.domain.ScoringRule;

/** 활성 궁합 점수 규칙 v1.0 읽기 (V14) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
class ScoringRuleReaderIntegrationTest {

	@Autowired
	ScoringRuleReader reader;

	@Test
	@DisplayName("활성 규칙 v1.0의 가중치(합 100)와 판정 기준을 읽는다")
	void readsActiveRule() {
		ScoringRule rule = reader.active();

		assertThat(rule.version()).isEqualTo("v1.0");
		ScoringRule.Weights w = rule.weights();
		assertThat(w.concern() + w.skinType() + w.preferred() + w.price() + w.review()).isEqualTo(100);
		assertThat(w.concern()).isEqualTo(35);
		assertThat(rule.thresholds().good()).isEqualTo(70);
		assertThat(rule.thresholds().minAvailableWeight()).isEqualTo(40);
		assertThat(rule.thresholds().reviewMinSamples()).isEqualTo(10);
	}
}
