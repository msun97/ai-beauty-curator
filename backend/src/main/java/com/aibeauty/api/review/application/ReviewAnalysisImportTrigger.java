package com.aibeauty.api.review.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 리뷰 파일을 등록하면 다음 주기를 기다리지 않고 분석 실행을 요청한다.
 * <p>
 * 커밋 뒤에 요청해야 방금 등록한 리뷰가 대기 리뷰로 보인다. 등록이 롤백되면 요청하지 않는다.
 * 이미 실행 중이면 건너뛴다 (다음 주기에 처리). app.ai.analysis.run-after-import=false면 끈다 (테스트).
 */
@Component
public class ReviewAnalysisImportTrigger {

	private static final Logger log = LoggerFactory.getLogger(ReviewAnalysisImportTrigger.class);

	private final ReviewAnalysisRunner runner;
	private final boolean enabled;

	public ReviewAnalysisImportTrigger(ReviewAnalysisRunner runner,
			@Value("${app.ai.analysis.run-after-import:true}") boolean enabled) {
		this.runner = runner;
		this.enabled = enabled;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onImported(ReviewsImportedEvent event) {
		if (!enabled) {
			return;
		}
		if (!runner.trigger()) {
			log.info("리뷰 분석이 이미 실행 중이라 등록 직후 실행은 건너뜁니다 (다음 주기에 처리): {}", event);
		}
	}
}
