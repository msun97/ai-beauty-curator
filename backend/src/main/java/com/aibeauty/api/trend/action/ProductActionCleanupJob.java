package com.aibeauty.api.trend.action;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.Period;
import java.time.ZoneId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 오래된 행동 기록(product_actions) 삭제. 개인정보 처리방침의 보관 기간 "수집일로부터 1년 후 삭제"를 지킨다.
 * 트렌드 점수·인기순은 최근 몇 주만 읽으므로 1년이 지난 기록을 지워도 결과가 달라지지 않는다.
 */
@Component
public class ProductActionCleanupJob {

	/** 수집일로부터 이만큼 지나면 지운다. 처리방침과 같아야 한다 */
	static final Period RETENTION = Period.ofYears(1);

	private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");
	private static final Logger log = LoggerFactory.getLogger(ProductActionCleanupJob.class);

	private final NamedParameterJdbcTemplate jdbc;
	private final Clock clock;

	public ProductActionCleanupJob(NamedParameterJdbcTemplate jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	@Scheduled(cron = "${app.trend.actions.cleanup-cron:0 40 3 * * *}", zone = "Asia/Seoul")
	public int deleteExpired() {
		Instant before = clock.instant().atZone(SERVICE_ZONE).minus(RETENTION).toInstant();
		int deleted = jdbc.update("DELETE FROM product_actions WHERE occurred_at < :before",
				new MapSqlParameterSource("before", Timestamp.from(before)));
		if (deleted > 0) {
			log.info("1년 지난 행동 기록 삭제: {}건", deleted);
		}
		return deleted;
	}
}
