package com.aibeauty.api.global.ai;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {

	@Bean
	LlmClient llmClient(AiProperties properties) {
		return switch (properties.provider()) {
			case CLAUDE -> new ClaudeLlmClient(properties);
			case GEMINI -> new GeminiLlmClient(properties);
			case DISABLED -> new DisabledLlmClient();
		};
	}
}
