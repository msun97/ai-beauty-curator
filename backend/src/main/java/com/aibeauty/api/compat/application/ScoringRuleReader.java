package com.aibeauty.api.compat.application;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.aibeauty.api.compat.domain.ScoringRule;

import tools.jackson.databind.json.JsonMapper;

/**
 * 지금 적용 중인 궁합 점수 규칙을 읽는다 (rule_versions.is_active, FR-REC-07).
 * 활성 규칙은 DB 제약(uk_rule_versions_active)상 하나뿐이다. 없으면 설정 오류라 바로 알린다.
 */
@Component
public class ScoringRuleReader {

	private final JdbcTemplate jdbc;
	private final JsonMapper jsonMapper;

	public ScoringRuleReader(JdbcTemplate jdbc, JsonMapper jsonMapper) {
		this.jdbc = jdbc;
		this.jsonMapper = jsonMapper;
	}

	public ScoringRule active() {
		List<ScoringRule> rules = jdbc.query(
				"SELECT id, version, weights::text AS weights, thresholds::text AS thresholds FROM rule_versions WHERE is_active",
				(rs, i) -> new ScoringRule(rs.getLong("id"), rs.getString("version"),
						jsonMapper.readValue(rs.getString("weights"), ScoringRule.Weights.class),
						jsonMapper.readValue(rs.getString("thresholds"), ScoringRule.Thresholds.class)));
		if (rules.isEmpty()) {
			throw new IllegalStateException("활성 궁합 점수 규칙(rule_versions.is_active)이 없습니다");
		}
		return rules.getFirst();
	}
}
