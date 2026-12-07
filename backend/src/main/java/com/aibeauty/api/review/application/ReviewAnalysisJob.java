package com.aibeauty.api.review.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 리뷰 분석 주기 실행 (FR-REV-02~05). 기본은 매시 30분(Asia/Seoul)이고, app.ai.analysis.cron에 "-"를 넣으면 꺼진다 (테스트 프로필).
 * <p>
 * 여기서는 실행만 요청하고 바로 끝난다. 실제 분석은 AI 전용 스레드에서 돌아, 스케줄러 스레드(다른 주기 작업과 함께 씀)를 붙잡지 않는다.
 * AI가 꺼져 있으면(app.ai.provider=disabled) 첫 묶음에서 바로 멈추므로 비용이 들지 않는다.
 */
@Component
public class ReviewAnalysisJob {

	private static final Logger log = LoggerFactory.getLogger(ReviewAnalysisJob.class);

	private final ReviewAnalysisRunner runner;

	public ReviewAnalysisJob(ReviewAnalysisRunner runner) {
		this.runner = runner;
	}

	@Scheduled(cron = "${app.ai.analysis.cron:0 30 * * * *}", zone = "Asia/Seoul")
	public void run() {
		if (!runner.trigger()) {
			log.info("이전 리뷰 분석이 아직 실행 중이라 이번 주기는 건너뜁니다");
		}
	}
}
