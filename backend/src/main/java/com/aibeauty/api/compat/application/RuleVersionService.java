package com.aibeauty.api.compat.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.compat.domain.RuleErrorCode;
import com.aibeauty.api.compat.domain.ScoringRule;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 궁합 점수 규칙 버전 관리 (FR-ADM-08, FR-REC-07). 버전은 만든 뒤 고치지 않는다 (DB 트리거 - V17).
 * 내용을 바꾸려면 새 버전을 만들고 활성을 옮긴다. 활성화하는 순간부터 새 추천·궁합 계산에 쓰이고,
 * 이미 저장된 추천은 저장 당시 버전으로 다시 계산할 수 있다.
 */
@Service
public class RuleVersionService {

	/** 가중치 합 비교 허용 오차 (소수 입력) */
	private static final double SUM_TOLERANCE = 1e-6;

	/** 직전 버전 대비 바뀐 값. 한쪽에만 있는 항목이면 다른 쪽은 null */
	public record Change(String key, Object before, Object after) {
	}

	private static final TypeReference<LinkedHashMap<String, Object>> JSON_OBJECT = new TypeReference<>() {
	};

	/** @param previous 직전 버전 (가장 먼저 만든 버전이면 비어 있음) */
	public record Detail(RuleVersion version, Optional<RuleVersion> previous, List<Change> changes) {
	}

	private final NamedParameterJdbcTemplate jdbc;
	private final JsonMapper jsonMapper;
	private final Clock clock;

	public RuleVersionService(NamedParameterJdbcTemplate jdbc, JsonMapper jsonMapper, Clock clock) {
		this.jdbc = jdbc;
		this.jsonMapper = jsonMapper;
		this.clock = clock;
	}

	/** 최근에 만든 버전부터 */
	@Transactional(readOnly = true)
	public List<RuleVersion> list() {
		return query("ORDER BY r.id DESC", new MapSqlParameterSource());
	}

	@Transactional(readOnly = true)
	public Detail detail(long id) {
		RuleVersion version = find(id).orElseThrow(() -> notFound(id));
		Optional<RuleVersion> previous = query("WHERE r.id < :id ORDER BY r.id DESC LIMIT 1",
				new MapSqlParameterSource("id", id)).stream().findFirst();
		return new Detail(version, previous, previous.map(p -> changes(p, version)).orElse(List.of()));
	}

	/** 새 버전을 비활성으로 만든다. 가중치 합이 100이 아니면 INVALID_RULE_WEIGHTS, 이름이 겹치면 RULE_VERSION_DUPLICATE */
	@Transactional
	public Detail create(long adminId, String version, ScoringRule.Weights weights, ScoringRule.Thresholds thresholds,
			String changeNote) {
		double sum = weights.concern() + weights.skinType() + weights.preferred() + weights.price() + weights.review();
		if (Math.abs(sum - 100) > SUM_TOLERANCE) {
			throw BusinessException.withArgs(RuleErrorCode.INVALID_RULE_WEIGHTS, formatNumber(sum));
		}
		long id;
		try {
			id = jdbc.queryForObject("""
					INSERT INTO rule_versions (version, weights, thresholds, change_note, is_active, created_by, created_at)
					VALUES (:version, CAST(:weights AS jsonb), CAST(:thresholds AS jsonb), :note, false, :adminId, :now)
					RETURNING id
					""", new MapSqlParameterSource("version", version)
				.addValue("weights", jsonMapper.writeValueAsString(weights))
				.addValue("thresholds", jsonMapper.writeValueAsString(thresholds))
				.addValue("note", changeNote.strip())
				.addValue("adminId", adminId)
				.addValue("now", Timestamp.from(clock.instant())), Long.class);
		} catch (DuplicateKeyException e) {
			throw new BusinessException(RuleErrorCode.RULE_VERSION_DUPLICATE, "version=" + version);
		}
		return detail(id);
	}

	/**
	 * 활성 버전을 바꾼다. 규칙 행 전체를 잠가 동시에 두 요청이 와도 하나씩 반영되고, 이미 활성이면 그대로 둔다.
	 * 활성 버전은 하나뿐이어야 하므로(uk_rule_versions_active) 기존 버전을 먼저 끈다.
	 */
	@Transactional
	public Detail activate(long id) {
		List<Long> ids = jdbc.queryForList("SELECT id FROM rule_versions ORDER BY id FOR UPDATE",
				new MapSqlParameterSource(), Long.class);
		if (!ids.contains(id)) {
			throw notFound(id);
		}
		MapSqlParameterSource params = new MapSqlParameterSource("id", id);
		jdbc.update("UPDATE rule_versions SET is_active = false WHERE is_active AND id <> :id", params);
		jdbc.update("UPDATE rule_versions SET is_active = true WHERE id = :id AND NOT is_active", params);
		return detail(id);
	}

	/** 새 버전의 항목 순서대로, 그다음 새 버전에서 빠진 항목. 숫자는 35와 35.0을 같게 본다 */
	static List<Change> changes(RuleVersion before, RuleVersion after) {
		Map<String, Object> old = before.values();
		Map<String, Object> now = after.values();
		Set<String> keys = new LinkedHashSet<>(now.keySet());
		keys.addAll(old.keySet());
		List<Change> changes = new ArrayList<>();
		for (String key : keys) {
			Object previous = old.get(key);
			Object current = now.get(key);
			if (!sameValue(previous, current)) {
				changes.add(new Change(key, previous, current));
			}
		}
		return changes;
	}

	private static boolean sameValue(Object a, Object b) {
		if (a instanceof Number x && b instanceof Number y) {
			return Double.compare(x.doubleValue(), y.doubleValue()) == 0;
		}
		return Objects.equals(a, b);
	}

	private Optional<RuleVersion> find(long id) {
		return query("WHERE r.id = :id", new MapSqlParameterSource("id", id)).stream().findFirst();
	}

	private List<RuleVersion> query(String tail, MapSqlParameterSource params) {
		return jdbc.query("""
				SELECT r.id, r.version, r.weights::text AS weights, r.thresholds::text AS thresholds, r.change_note,
				       r.is_active, r.created_by, r.created_at,
				       (SELECT count(*) FROM recommendations rec WHERE rec.rule_version_id = r.id) AS recommendation_count
				FROM rule_versions r
				""" + tail, params, (rs, n) -> new RuleVersion(rs.getLong("id"), rs.getString("version"),
				jsonMapper.readValue(rs.getString("weights"), JSON_OBJECT),
				jsonMapper.readValue(rs.getString("thresholds"), JSON_OBJECT),
				rs.getString("change_note"), rs.getBoolean("is_active"), (Long) rs.getObject("created_by", Long.class),
				rs.getTimestamp("created_at").toInstant(), rs.getLong("recommendation_count")));
	}

	private static BusinessException notFound(long id) {
		return new BusinessException(CommonErrorCode.NOT_FOUND, "ruleVersionId=" + id);
	}

	private static String formatNumber(double value) {
		return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
	}
}
