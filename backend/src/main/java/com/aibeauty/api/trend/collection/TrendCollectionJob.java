package com.aibeauty.api.trend.collection;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 주 1회 외부 관심도 수집 (FR-TRD-06). 기본은 매주 월요일 04:00(Asia/Seoul)이고,
 * app.trend.collection.cron에 "-"를 넣으면 꺼진다 (테스트 프로필).
 */
@Component
public class TrendCollectionJob {

	private static final Logger log = LoggerFactory.getLogger(TrendCollectionJob.class);

	private final TrendCollectionService collectionService;

	public TrendCollectionJob(TrendCollectionService collectionService) {
		this.collectionService = collectionService;
	}

	@Scheduled(cron = "${app.trend.collection.cron:0 0 4 * * MON}", zone = "Asia/Seoul")
	public void collect() {
		try {
			collectionService.collect();
		} catch (RuntimeException e) {
			// 배치 기록조차 남기지 못한 경우 (DB 장애 등). 다음 주기에 다시 시도한다
			log.error("외부 관심도 수집 배치를 실행하지 못했습니다", e);
		}
	}
}
