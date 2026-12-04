package com.aibeauty.api.global.ai;

/** app.ai.provider=disabled: 호출하지 않고 실패로 돌린다. 분석은 멈추지만 다른 기능은 그대로 동작한다 (NFR-REL-01) */
public class DisabledLlmClient implements LlmClient {

	@Override
	public LlmResponse complete(LlmRequest request) {
		throw LlmException.unavailable("AI 분석이 꺼져 있음 (app.ai.provider=disabled)", null);
	}
}
