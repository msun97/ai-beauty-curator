package com.aibeauty.api.trend.snapshot;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.aibeauty.api.trend.collection.TrendCollectionService;
import com.aibeauty.api.trend.snapshot.TrendCalculator.Input;
import com.aibeauty.api.trend.snapshot.TrendCalculator.Item;

import tools.jackson.databind.json.JsonMapper;

/**
 * 주간 트렌드 스냅샷 (FR-TRD-02·03·04). 대상 주의 순위를 산정 방식·가중치·신호별 증가율과 함께 저장한다.
 *
 * <ul>
 * <li>대상 주를 담은 수집 배치가 없거나 순위에 오를 대상이 없으면 만들지 않는다. 화면은 직전 스냅샷을 그대로 보여준다 (NFR-REL-03).</li>
 * <li>같은 주를 다시 만들면 그 주 스냅샷을 바꿔 쓴다 (수집을 다시 돌린 뒤 반영).</li>
 * </ul>
 */
@Service
public class TrendSnapshotService {

	private static final Logger log = LoggerFactory.getLogger(TrendSnapshotService.class);

	public record Result(TrendTarget target, LocalDate weekStart, long snapshotId, int items) {
	}

	private final TrendInputLoader inputLoader;
	private final NamedParameterJdbcTemplate jdbc;
	private final TransactionTemplate transaction;
	private final JsonMapper jsonMapper;
	private final Clock clock;

	public TrendSnapshotService(TrendInputLoader inputLoader, NamedParameterJdbcTemplate jdbc,
			TransactionTemplate transaction, JsonMapper jsonMapper, Clock clock) {
		this.inputLoader = inputLoader;
		this.jdbc = jdbc;
		this.transaction = transaction;
		this.jsonMapper = jsonMapper;
		this.clock = clock;
	}

	/** 지난주(지난 일요일까지의 월~일) 상품·성분 스냅샷 */
	public List<Result> createForLastWeek() {
		return create(lastWeekStart(clock));
	}

	/** 지난주(지난 일요일까지의 월~일)의 월요일. 오늘이 일요일이어도 지난주 일요일까지다 */
	public static LocalDate lastWeekStart(Clock clock) {
		return LocalDate.now(clock.withZone(TrendCollectionService.ZONE))
			.with(TemporalAdjusters.previous(DayOfWeek.SUNDAY))
			.minusDays(6);
	}

	public List<Result> create(LocalDate weekStart) {
		List<Result> results = new ArrayList<>();
		for (TrendTarget target : TrendTarget.values()) {
			create(TrendRule.V1, target, weekStart).ifPresent(results::add);
		}
		return results;
	}

	public Optional<Result> create(TrendRule rule, TrendTarget target, LocalDate weekStart) {
		if (weekStart.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new IllegalArgumentException("주의 시작일(월요일)이 아닙니다: " + weekStart);
		}
		if (!inputLoader.collected(weekStart)) {
			log.warn("{} 주를 담은 외부 관심도 수집이 없어 {} 트렌드 스냅샷을 만들지 않습니다 (직전 스냅샷 유지)", weekStart, target);
			return Optional.empty();
		}
		Map<Long, Input> inputs = inputLoader.inputs(target, weekStart, rule.baseWeeks());
		List<Item> items = TrendCalculator.rank(rule, inputs.values(), inputLoader.previousRanks(target, weekStart));
		if (items.isEmpty()) {
			log.warn("{} 주에 순위에 오를 {} 대상이 없어 트렌드 스냅샷을 만들지 않습니다 (직전 스냅샷 유지)", weekStart, target);
			return Optional.empty();
		}
		long snapshotId = transaction.execute(status -> save(rule, target, weekStart, items));
		log.info("{} 트렌드 스냅샷 저장 ({} 주, {}위까지, snapshot={})", target, weekStart, items.size(), snapshotId);
		return Optional.of(new Result(target, weekStart, snapshotId, items.size()));
	}

	private long save(TrendRule rule, TrendTarget target, LocalDate weekStart, List<Item> items) {
		jdbc.update("DELETE FROM trend_snapshots WHERE target_type = :type AND period_start = :week",
				new MapSqlParameterSource("type", target.name()).addValue("week", weekStart));
		long snapshotId = jdbc.queryForObject("""
				INSERT INTO trend_snapshots (target_type, period_start, period_end, method_version, weights, created_at)
				VALUES (:type, :week, :weekEnd, :version, CAST(:weights AS jsonb), :now) RETURNING id
				""", new MapSqlParameterSource("type", target.name())
			.addValue("week", weekStart)
			.addValue("weekEnd", weekStart.plusDays(6))
			.addValue("version", rule.methodVersion())
			.addValue("weights", jsonMapper.writeValueAsString(rule.toWeights()))
			.addValue("now", Timestamp.from(clock.instant())), Long.class);
		SqlParameterSource[] rows = items.stream()
			.map(item -> new MapSqlParameterSource()
				.addValue("snapshotId", snapshotId)
				.addValue("targetId", item.targetId())
				.addValue("rank", item.rank())
				.addValue("total", item.totalScore())
				.addValue("search", item.searchGrowthRate())
				.addValue("service", item.serviceGrowthRate())
				.addValue("previous", item.previousRank())
				.addValue("change", item.rankChange().name()))
			.toArray(SqlParameterSource[]::new);
		jdbc.batchUpdate("INSERT INTO trend_snapshot_items (snapshot_id, " + target.column
				+ ", rank, total_score, search_growth_rate, service_growth_rate, previous_rank, rank_change) "
				+ "VALUES (:snapshotId, :targetId, :rank, :total, :search, :service, :previous, :change)", rows);
		return snapshotId;
	}
}
