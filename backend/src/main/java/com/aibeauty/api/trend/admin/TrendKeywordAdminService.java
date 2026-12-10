package com.aibeauty.api.trend.admin;

import java.sql.Array;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;

/**
 * 트렌드 키워드 그룹 관리 (FR-ADM-09, docs/trend.md).
 * 그룹은 상품 또는 성분 하나에 속하고, 매주 수집 작업이 활성 그룹의 검색어로 네이버 데이터랩 검색량을 모은다.
 * 수집 기록이 그룹을 참조하므로 지우지 않고 끈다(is_active).
 */
@Service
public class TrendKeywordAdminService {

	public enum TargetType {
		PRODUCT, INGREDIENT
	}

	public record Group(long id, boolean anchor, TargetType targetType, Long targetId, String targetName,
			String groupName, List<String> keywords, List<String> excludeKeywords, boolean active, Instant updatedAt) {
	}

	public record Command(TargetType targetType, long targetId, String groupName, List<String> keywords,
			List<String> excludeKeywords, boolean active) {
	}

	public record Target(long id, String name) {
	}

	/** 수집 실행 한 번 (trend_collection_batches) */
	public record Batch(long id, LocalDate periodStart, LocalDate periodEnd, String status, int requestCount,
			String errorMessage, Instant startedAt, Instant finishedAt) {
	}

	private static final String GROUP_SELECT = """
			SELECT k.id, k.is_anchor, k.product_id, k.ingredient_id, k.group_name, k.keywords, k.exclude_keywords,
			       k.is_active, k.updated_at,
			       CASE WHEN k.product_id IS NOT NULL THEN b.name || ' ' || p.name ELSE i.standard_name END AS target_name
			FROM trend_keywords k
			LEFT JOIN products p ON p.id = k.product_id
			LEFT JOIN brands b ON b.id = p.brand_id
			LEFT JOIN ingredients i ON i.id = k.ingredient_id
			""";

	private final NamedParameterJdbcTemplate jdbc;
	private final Clock clock;

	public TrendKeywordAdminService(NamedParameterJdbcTemplate jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	/** 기준 그룹이 먼저, 나머지는 최근 수정 순 */
	@Transactional(readOnly = true)
	public List<Group> list() {
		return jdbc.query(GROUP_SELECT + " ORDER BY k.is_anchor DESC, k.updated_at DESC, k.id DESC",
				(rs, i) -> toGroup(rs));
	}

	@Transactional
	public Group create(Command command) {
		validateTarget(command);
		long id;
		try {
			id = jdbc.queryForObject("""
					INSERT INTO trend_keywords (product_id, ingredient_id, group_name, keywords, exclude_keywords,
					                            is_anchor, is_active, updated_at)
					VALUES (:productId, :ingredientId, :groupName, CAST(:keywords AS text[]), CAST(:excludes AS text[]),
					        false, :active, :now)
					RETURNING id
					""", params(command), Long.class);
		}
		catch (DuplicateKeyException e) {
			throw new BusinessException(TrendErrorCode.GROUP_NAME_DUPLICATE, command.groupName());
		}
		return find(id);
	}

	@Transactional
	public Group update(long id, Command command) {
		Group current = find(id);
		if (current.anchor()) {
			throw new BusinessException(TrendErrorCode.ANCHOR_NOT_EDITABLE);
		}
		validateTarget(command, id);
		try {
			jdbc.update("""
					UPDATE trend_keywords
					SET product_id = :productId, ingredient_id = :ingredientId, group_name = :groupName,
					    keywords = CAST(:keywords AS text[]), exclude_keywords = CAST(:excludes AS text[]),
					    is_active = :active, updated_at = :now
					WHERE id = :id
					""", params(command).addValue("id", id));
		}
		catch (DuplicateKeyException e) {
			throw new BusinessException(TrendErrorCode.GROUP_NAME_DUPLICATE, command.groupName());
		}
		return find(id);
	}

	/** 그룹 대상 검색: 상품은 브랜드·상품명, 성분은 표준명·별칭. 최대 20개 */
	@Transactional(readOnly = true)
	public List<Target> searchTargets(TargetType type, String query) {
		String like = "%" + (query == null ? "" : query.strip()) + "%";
		MapSqlParameterSource params = new MapSqlParameterSource("like", like);
		if (type == TargetType.PRODUCT) {
			return jdbc.query("""
					SELECT p.id, b.name || ' ' || p.name AS name
					FROM products p JOIN brands b ON b.id = p.brand_id
					WHERE p.name ILIKE :like OR b.name ILIKE :like
					ORDER BY p.updated_at DESC, p.id DESC
					LIMIT 20
					""", params, (rs, i) -> new Target(rs.getLong("id"), rs.getString("name")));
		}
		return jdbc.query("""
				SELECT i.id, i.standard_name AS name
				FROM ingredients i
				WHERE i.standard_name ILIKE :like
				   OR EXISTS (SELECT 1 FROM ingredient_aliases a WHERE a.ingredient_id = i.id AND a.alias ILIKE :like)
				ORDER BY length(i.standard_name), i.id
				LIMIT 20
				""", params, (rs, i) -> new Target(rs.getLong("id"), rs.getString("name")));
	}

	/** 최근 수집 실행 */
	@Transactional(readOnly = true)
	public List<Batch> recentBatches(int limit) {
		return jdbc.query("""
				SELECT id, period_start, period_end, status, request_count, error_message, started_at, finished_at
				FROM trend_collection_batches
				ORDER BY started_at DESC, id DESC
				LIMIT :limit
				""", new MapSqlParameterSource("limit", limit), (rs, i) -> {
			Timestamp finished = rs.getTimestamp("finished_at");
			return new Batch(rs.getLong("id"), rs.getDate("period_start").toLocalDate(),
					rs.getDate("period_end").toLocalDate(), rs.getString("status"), rs.getInt("request_count"),
					rs.getString("error_message"), rs.getTimestamp("started_at").toInstant(),
					finished == null ? null : finished.toInstant());
		});
	}

	// --- 내부 ---------------------------------------------------------------------

	private Group find(long id) {
		return jdbc.query(GROUP_SELECT + " WHERE k.id = :id", new MapSqlParameterSource("id", id),
				(rs, i) -> toGroup(rs)).stream().findFirst()
			.orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "trendKeywordId=" + id));
	}

	private void validateTarget(Command command) {
		validateTarget(command, null);
	}

	/** 대상이 있는지, 그 대상에 다른 그룹이 이미 있는지 (한 대상에 그룹 하나) */
	private void validateTarget(Command command, Long selfId) {
		String table = command.targetType() == TargetType.PRODUCT ? "products" : "ingredients";
		String column = command.targetType() == TargetType.PRODUCT ? "product_id" : "ingredient_id";
		MapSqlParameterSource params = new MapSqlParameterSource("targetId", command.targetId())
			.addValue("selfId", selfId);
		Boolean exists = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM " + table + " WHERE id = :targetId)",
				params, Boolean.class);
		if (!Boolean.TRUE.equals(exists)) {
			throw new BusinessException(TrendErrorCode.TARGET_NOT_FOUND, table + "=" + command.targetId());
		}
		Boolean taken = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM trend_keywords WHERE " + column
				+ " = :targetId AND (CAST(:selfId AS bigint) IS NULL OR id <> :selfId))", params, Boolean.class);
		if (Boolean.TRUE.equals(taken)) {
			throw new BusinessException(TrendErrorCode.TARGET_DUPLICATE, table + "=" + command.targetId());
		}
	}

	private MapSqlParameterSource params(Command command) {
		boolean product = command.targetType() == TargetType.PRODUCT;
		return new MapSqlParameterSource()
			.addValue("productId", product ? command.targetId() : null)
			.addValue("ingredientId", product ? null : command.targetId())
			.addValue("groupName", command.groupName().strip())
			.addValue("keywords", clean(command.keywords()))
			.addValue("excludes", clean(command.excludeKeywords()))
			.addValue("active", command.active())
			.addValue("now", Timestamp.from(clock.instant()));
	}

	/** 앞뒤 공백을 지우고, 빈 값과 중복(대소문자 무시)을 뺀다 */
	static String[] clean(List<String> values) {
		Map<String, String> unique = new LinkedHashMap<>();
		values.stream().map(String::strip).filter(v -> !v.isEmpty())
			.forEach(v -> unique.putIfAbsent(v.toLowerCase(), v));
		return unique.values().toArray(String[]::new);
	}

	private static Group toGroup(java.sql.ResultSet rs) throws SQLException {
		long productId = rs.getLong("product_id");
		boolean hasProduct = !rs.wasNull();
		long ingredientId = rs.getLong("ingredient_id");
		boolean hasIngredient = !rs.wasNull();
		TargetType type = hasProduct ? TargetType.PRODUCT : hasIngredient ? TargetType.INGREDIENT : null;
		Long targetId = hasProduct ? Long.valueOf(productId) : hasIngredient ? Long.valueOf(ingredientId) : null;
		return new Group(rs.getLong("id"), rs.getBoolean("is_anchor"), type, targetId, rs.getString("target_name"),
				rs.getString("group_name"), strings(rs.getArray("keywords")), strings(rs.getArray("exclude_keywords")),
				rs.getBoolean("is_active"), rs.getTimestamp("updated_at").toInstant());
	}

	private static List<String> strings(Array array) throws SQLException {
		return array == null ? List.of() : Arrays.asList((String[]) array.getArray());
	}
}
