package com.aibeauty.api.global.ai;

import java.util.Map;

/**
 * LLM 호출 한 번. 재시도·비용 기록·상한 확인은 {@link AiGateway}가 맡고, 구현체는 요청을 그대로 한 번만 보낸다.
 */
public interface LlmClient {

	LlmResponse complete(LlmRequest request);

	/**
	 * @param system system 메시지 (프롬프트)
	 * @param user user 메시지
	 * @param jsonSchema 응답이 따라야 할 JSON 스키마 (구조화 출력). 내용 검사는 호출한 쪽이 따로 한다
	 */
	record LlmRequest(String system, String user, Map<String, Object> jsonSchema) {
	}

	/**
	 * @param text 응답 텍스트 (JSON)
	 * @param model 실제로 응답한 모델 (거절 시 다른 모델로 넘어가면 그 모델)
	 */
	record LlmResponse(String text, String model, long inputTokens, long outputTokens) {
	}
}
