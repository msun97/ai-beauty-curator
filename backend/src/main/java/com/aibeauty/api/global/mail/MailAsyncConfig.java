package com.aibeauty.api.global.mail;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 인증 메일 발송 전용 스레드 (FIX-015). 메일 발송(SMTP)이 요청 응답을 붙잡지 않게 따로 보낸다.
 *
 * - 대기열이 가득 차면 경고 로그만 남기고 버린다. 요청 스레드에서 대신 보내면(CallerRuns) 다시 응답이 멈추기 때문이다.
 *   사용자는 60초 뒤 다시 받을 수 있다.
 * - 서버를 종료할 때는 보내던 메일을 잠시 기다린다.
 * - app.mail.async=false(테스트)면 요청 스레드에서 바로 보낸다. 메일 목(mock) 호출을 바로 확인할 수 있게 하기 위해서다.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
public class MailAsyncConfig {

	public static final String MAIL_EXECUTOR = "mailExecutor";

	private static final Logger log = LoggerFactory.getLogger(MailAsyncConfig.class);

	/** 다른 비동기 작업이 이 스레드를 함께 쓰지 않도록, 이름으로 지정할 때만 쓰이게 한다 */
	@Bean(name = MAIL_EXECUTOR, defaultCandidate = false)
	public Executor mailExecutor(@Value("${app.mail.async:true}") boolean async) {
		if (!async) {
			return new SyncTaskExecutor();
		}
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setThreadNamePrefix("mail-");
		executor.setCorePoolSize(2);
		executor.setMaxPoolSize(4);
		executor.setQueueCapacity(100);
		executor.setRejectedExecutionHandler(dropWithWarning());
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(10);
		executor.initialize();
		return executor;
	}

	private static ThreadPoolExecutor.DiscardPolicy dropWithWarning() {
		return new ThreadPoolExecutor.DiscardPolicy() {
			@Override
			public void rejectedExecution(Runnable task, ThreadPoolExecutor executor) {
				log.warn("메일 발송 대기열이 가득 차 발송하지 못했습니다 (대기 {}건). 사용자는 다시 요청해야 합니다.",
						executor.getQueue().size());
			}
		};
	}
}
