package com.aibeauty.api.global.ai;

import java.util.concurrent.Executor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * AI 작업(리뷰 분석·요약) 전용 실행 스레드 (NFR-PERF-04).
 *
 * - AI 호출은 묶음 하나에 수십 초~수 분이 걸린다. 스케줄러 스레드(기본 1개)나 요청 스레드에서 돌리면 다른 주기 작업과 응답이 밀리므로 여기서 돌린다.
 * - 스레드는 1개다. 호출 속도 제한·비용을 넘지 않고, 같은 리뷰를 동시에 두 번 분석하지 않게 하기 위해서다.
 * - 대기열이 차면 TaskRejectedException으로 거절한다. 부른 쪽이 실행 중 표시를 되돌리고 건너뛴다 (대기 리뷰는 다음 실행에서 처리).
 * - 서버를 종료할 때는 진행 중인 작업을 잠시 기다린다. 끊겨도 저장은 묶음 단위라 남은 리뷰는 대기로 남는다.
 * - app.ai.async=false(테스트)면 부른 스레드에서 바로 실행한다. 테스트가 결과를 바로 확인할 수 있게 하기 위해서다.
 */
@Configuration(proxyBeanMethods = false)
public class AiAsyncConfig {

	public static final String AI_EXECUTOR = "aiExecutor";

	/** 다른 비동기 작업이 이 스레드를 함께 쓰지 않도록, 이름으로 지정할 때만 쓰이게 한다 */
	@Bean(name = AI_EXECUTOR, defaultCandidate = false)
	public Executor aiExecutor(@Value("${app.ai.async:true}") boolean async) {
		if (!async) {
			return new SyncTaskExecutor();
		}
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setThreadNamePrefix("ai-");
		executor.setCorePoolSize(1);
		executor.setMaxPoolSize(1);
		executor.setQueueCapacity(1);
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(30);
		executor.initialize();
		return executor;
	}
}
