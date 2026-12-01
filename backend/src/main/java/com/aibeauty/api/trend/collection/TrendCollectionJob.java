package com.aibeauty.api.trend.collection;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.aibeauty.api.trend.snapshot.TrendSnapshotService;

/**
 * 주간 트렌드 배치: 외부 관심도 수집(FR-TRD-06) → 지난주 트렌드 스냅샷(FR-TRD-02·03) 순서로 실행한다.
 * 기본은 매주 월요일 04:00(Asia/Seoul)이고, app.trend.collection.cron에 "-"를 넣으면 꺼진다 (테스트 프로필).
 * 수집이 실패해도 스냅샷 단계는 실행되며, 지난주를 담은 수집이 없으면 스냅샷을 만들지 않아 직전 스냅샷이 유지된다.
 */
@Component
public class TrendCollectionJob {

	private static final Logger log = LoggerFactory.getLogger(TrendCollectionJob.class);

	private final TrendCollectionService collectionService;
	private final TrendSnapshotService snapshotService;

	public TrendCollectionJob(TrendCollectionService collectionService, TrendSnapshotService snapshotService) {
		this.collectionService = collectionService;
		this.snapshotService = snapshotService;
	}

	@Scheduled(cron = "${app.trend.collection.cron:0 0 4 * * MON}", zone = "Asia/Seoul")
	public void run() {
		try {
			collectionService.collect();
		} catch (RuntimeException e) {
			// 배치 기록조차 남기지 못한 경우 (DB 장애 등). 다음 주기에 다시 시도한다
			log.error("외부 관심도 수집 배치를 실행하지 못했습니다", e);
		}
		try {
			snapshotService.createForLastWeek();
		} catch (RuntimeException e) {
			log.error("트렌드 스냅샷을 만들지 못했습니다 (직전 스냅샷 유지)", e);
		}
	}
}
