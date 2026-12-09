package com.aibeauty.api.trend.snapshot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import com.aibeauty.api.trend.collection.TrendCollectionService;
import com.aibeauty.api.trend.snapshot.TrendCalculator.Input;
import com.aibeauty.api.trend.snapshot.TrendCalculator.Signal;

/**
 * 트렌드 산정 입력. 대상 주(weekStart, 월요일)와 직전 N주의 신호를 대상별로 모은다.
 *
 * <ul>
 * <li>검색: 활성 키워드 그룹마다 대상 주를 담은 가장 최근 수집 배치(SUCCESS·PARTIAL)의 보정값.
 * 보정 기준이 배치마다 다를 수 있어 대상 주와 직전 주는 같은 배치 안의 값끼리만 비교한다.
 * 직전 N주 값이 모두 있어야 직전 평균을 낸다. 한 대상에 그룹이 여럿이면 ID가 가장 작은 그룹을 쓴다.</li>
 * <li>서비스: product_actions를 (사용자, 대상, 행동 종류, 주) 기준으로 중복을 뺀 건수. 주는 Asia/Seoul 기준 월~일</li>
 * <li>숨긴 상품은 대상에서 뺀다.</li>
 * </ul>
 */
@Component
public class TrendInputLoader {

	private final NamedParameterJdbcTemplate jdbc;

	public TrendInputLoader(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** 대상 주를 담은 수집 배치(SUCCESS·PARTIAL)가 있는지. 없으면 스냅샷을 만들지 않는다 (직전 스냅샷 유지) */
	public boolean collected(LocalDate weekStart) {
		return Boolean.TRUE.equals(jdbc.queryForObject("""
				SELECT EXISTS (SELECT 1 FROM trend_collection_batches
				               WHERE status IN ('SUCCESS', 'PARTIAL') AND period_start <= :week AND period_end >= :weekEnd)
				""", new MapSqlParameterSource("week", weekStart).addValue("weekEnd", weekStart.plusDays(6)), Boolean.class));
	}

	/** 대상 ID 순으로 정렬된 입력 (검색·서비스 중 하나라도 있는 대상) */
	public Map<Long, Input> inputs(TrendTarget target, LocalDate weekStart, int baseWeeks) {
		Map<Long, Signal> search = search(target, weekStart, baseWeeks);
		Map<Long, Signal> service = service(target, weekStart, baseWeeks);
		Set<Long> ids = new TreeSet<>(search.keySet());
		ids.addAll(service.keySet());
		Map<Long, Input> inputs = new LinkedHashMap<>();
		ids.forEach(id -> inputs.put(id, new Input(id, search.get(id), service.get(id))));
		return inputs;
	}

	/** 지난주 스냅샷의 대상 ID별 순위. 지난주 스냅샷이 없으면 비어 있다 */
	public Map<Long, Integer> previousRanks(TrendTarget target, LocalDate weekStart) {
		Map<Long, Integer> ranks = new HashMap<>();
		jdbc.query("SELECT i." + target.column + " AS target_id, i.rank FROM trend_snapshot_items i "
				+ "JOIN trend_snapshots s ON s.id = i.snapshot_id "
				+ "WHERE s.target_type = :type AND s.period_start = :previous",
				new MapSqlParameterSource("type", target.name()).addValue("previous", weekStart.minusWeeks(1)),
				rs -> {
					ranks.put(rs.getLong("target_id"), rs.getInt("rank"));
				});
		return ranks;
	}

	Map<Long, Signal> search(TrendTarget target, LocalDate weekStart, int baseWeeks) {
		String sql = """
				WITH latest AS (
				    SELECT DISTINCT ON (d.trend_keyword_id) d.trend_keyword_id, d.batch_id
				    FROM search_trend_data d
				    JOIN trend_collection_batches b ON b.id = d.batch_id
				    WHERE d.week_start = :week AND b.status IN ('SUCCESS', 'PARTIAL')
				    ORDER BY d.trend_keyword_id, b.id DESC
				)
				SELECT k.%1$s AS target_id, k.id AS keyword_id,
				       max(d.normalized_value) FILTER (WHERE d.week_start = :week) AS recent,
				       avg(d.normalized_value) FILTER (WHERE d.week_start >= :baseStart AND d.week_start < :week) AS base,
				       count(d.normalized_value) FILTER (WHERE d.week_start >= :baseStart AND d.week_start < :week) AS base_count
				FROM latest l
				JOIN trend_keywords k ON k.id = l.trend_keyword_id
				JOIN search_trend_data d ON d.trend_keyword_id = l.trend_keyword_id AND d.batch_id = l.batch_id
				%2$s
				WHERE k.is_active AND NOT k.is_anchor AND k.%1$s IS NOT NULL
				GROUP BY k.%1$s, k.id
				ORDER BY k.%1$s, k.id
				""".formatted(target.column, activeProductJoin(target, "k"));
		Map<Long, Signal> signals = new HashMap<>();
		jdbc.query(sql, new MapSqlParameterSource("week", weekStart).addValue("baseStart", weekStart.minusWeeks(baseWeeks)),
				rs -> {
					long id = rs.getLong("target_id");
					BigDecimal base = rs.getLong("base_count") >= baseWeeks ? rs.getBigDecimal("base") : null;
					signals.putIfAbsent(id, new Signal(rs.getBigDecimal("recent"), base));
				});
		return signals;
	}

	Map<Long, Signal> service(TrendTarget target, LocalDate weekStart, int baseWeeks) {
		LocalDate baseStart = weekStart.minusWeeks(baseWeeks);
		String sql = """
				SELECT a.target_id,
				       count(*) FILTER (WHERE a.week = :week) AS recent,
				       count(*) FILTER (WHERE a.week >= :baseStart AND a.week < :week) AS base_total
				FROM (SELECT DISTINCT pa.actor_key, pa.%1$s AS target_id, pa.action_type,
				             date_trunc('week', pa.occurred_at AT TIME ZONE 'Asia/Seoul')::date AS week
				      FROM product_actions pa
				      %2$s
				      WHERE pa.%1$s IS NOT NULL AND pa.occurred_at >= :from AND pa.occurred_at < :to) a
				GROUP BY a.target_id
				""".formatted(target.column, activeProductJoin(target, "pa"));
		Map<Long, Signal> signals = new HashMap<>();
		jdbc.query(sql, new MapSqlParameterSource("week", weekStart)
			.addValue("baseStart", baseStart)
			.addValue("from", Timestamp.from(baseStart.atStartOfDay(TrendCollectionService.ZONE).toInstant()))
			.addValue("to", Timestamp.from(weekStart.plusWeeks(1).atStartOfDay(TrendCollectionService.ZONE).toInstant())),
				rs -> {
					BigDecimal base = BigDecimal.valueOf(rs.getLong("base_total"))
						.divide(BigDecimal.valueOf(baseWeeks), 3, RoundingMode.HALF_UP);
					signals.put(rs.getLong("target_id"), new Signal(BigDecimal.valueOf(rs.getLong("recent")), base));
				});
		return signals;
	}

	private static String activeProductJoin(TrendTarget target, String alias) {
		return target == TrendTarget.PRODUCT
				? "JOIN products p ON p.id = " + alias + ".product_id AND p.status = 'ACTIVE'"
				: "";
	}
}
