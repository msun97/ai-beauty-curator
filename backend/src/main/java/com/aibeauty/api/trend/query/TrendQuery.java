package com.aibeauty.api.trend.query;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.aibeauty.api.trend.snapshot.TrendCalculator.RankChange;
import com.aibeauty.api.trend.snapshot.TrendTarget;

/**
 * 저장된 트렌드 스냅샷 조회 (FR-TRD-01·02). 계산은 하지 않는다.
 * 목록은 다음 페이지 여부를 알 수 있게 size + 1개를 읽는다.
 */
@Repository
public class TrendQuery {

	private static final String RANK_COLUMNS = """
			i.rank, i.rank_change, i.previous_rank, i.search_growth_rate, i.service_growth_rate
			""";

	private final NamedParameterJdbcTemplate jdbc;

	public TrendQuery(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** 대상 주가 가장 최근인 스냅샷 */
	public Optional<TrendSnapshotRef> latest(TrendTarget target) {
		return jdbc.query("""
				SELECT id, target_type, period_start, period_end, method_version, weights::text AS weights
				FROM trend_snapshots WHERE target_type = :type
				ORDER BY period_start DESC LIMIT 1
				""", new MapSqlParameterSource("type", target.name()), TrendQuery::snapshot).stream().findFirst();
	}

	/** 이 대상의 스냅샷. 다른 대상의 ID면 비어 있다 */
	public Optional<TrendSnapshotRef> find(TrendTarget target, long snapshotId) {
		return jdbc.query("""
				SELECT id, target_type, period_start, period_end, method_version, weights::text AS weights
				FROM trend_snapshots WHERE id = :id AND target_type = :type
				""", new MapSqlParameterSource("id", snapshotId).addValue("type", target.name()), TrendQuery::snapshot)
			.stream().findFirst();
	}

	/** 상품 순위. 숨긴 상품은 뺀다 */
	public List<TrendRankRow> products(long snapshotId, int page, int size) {
		return jdbc.query("SELECT i.product_id AS target_id, " + RANK_COLUMNS + """
				FROM trend_snapshot_items i
				JOIN products p ON p.id = i.product_id AND p.status = 'ACTIVE'
				WHERE i.snapshot_id = :id
				ORDER BY i.rank
				LIMIT :limit OFFSET :offset
				""", pageParams(snapshotId, page, size), (rs, n) -> rank(rs));
	}

	/** 성분 순위와 성분 정보 */
	public List<TrendIngredientRow> ingredients(long snapshotId, int page, int size) {
		return jdbc.query("SELECT i.ingredient_id AS target_id, " + RANK_COLUMNS + """
				, g.standard_name, g.description,
				  (SELECT count(DISTINCT pi.product_id) FROM product_ingredients pi
				   JOIN products p ON p.id = pi.product_id AND p.status = 'ACTIVE'
				   WHERE pi.ingredient_id = g.id) AS product_count
				FROM trend_snapshot_items i
				JOIN ingredients g ON g.id = i.ingredient_id
				WHERE i.snapshot_id = :id
				ORDER BY i.rank
				LIMIT :limit OFFSET :offset
				""", pageParams(snapshotId, page, size), (rs, n) -> new TrendIngredientRow(rank(rs),
				rs.getString("standard_name"), rs.getString("description"), rs.getLong("product_count")));
	}

	private static MapSqlParameterSource pageParams(long snapshotId, int page, int size) {
		return new MapSqlParameterSource("id", snapshotId)
			.addValue("limit", size + 1)
			.addValue("offset", (long) page * size);
	}

	private static TrendSnapshotRef snapshot(ResultSet rs, int rowNum) throws SQLException {
		return new TrendSnapshotRef(rs.getLong("id"), TrendTarget.valueOf(rs.getString("target_type")),
				rs.getObject("period_start", LocalDate.class), rs.getObject("period_end", LocalDate.class),
				rs.getString("method_version"), rs.getString("weights"));
	}

	private static TrendRankRow rank(ResultSet rs) throws SQLException {
		return new TrendRankRow(rs.getLong("target_id"), rs.getInt("rank"), RankChange.valueOf(rs.getString("rank_change")),
				rs.getObject("previous_rank", Integer.class), rs.getBigDecimal("search_growth_rate"),
				rs.getBigDecimal("service_growth_rate"));
	}
}
