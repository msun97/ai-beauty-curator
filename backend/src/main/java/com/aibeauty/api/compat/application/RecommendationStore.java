package com.aibeauty.api.compat.application;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.compat.domain.Badge;
import com.aibeauty.api.compat.domain.CompatResult;
import com.aibeauty.api.compat.domain.ExclusionReason;
import com.aibeauty.api.compat.domain.ExclusionResult;
import com.aibeauty.api.compat.domain.ScoringProfile;
import com.aibeauty.api.compat.domain.ScoringRule;

import tools.jackson.databind.json.JsonMapper;

/**
 * 추천 결과와 근거 저장·조회 (FR-REC-02·04·07, docs/scoring.md 저장과 재현).
 * 규칙 버전·프로필 사본·제외 내역·순위별 근거를 함께 저장해, 나중에 같은 근거를 다시 보여주고 재현할 수 있다.
 * 프로필 사본은 피부 정보라 동의 철회(FIX-013)·탈퇴 시 함께 지워진다.
 */
@Service
public class RecommendationStore {

	/**
	 * 회원별로 남기는 최근 추천 수. 추천에는 피부 정보 사본이 들어 있어 오래 쌓아 두지 않는다
	 * (개인정보 처리방침: 최근 10회분만 보관, 동의 철회·탈퇴 시 즉시 삭제).
	 */
	public static final int KEEP_PER_USER = 10;

	private final NamedParameterJdbcTemplate jdbc;
	private final JsonMapper jsonMapper;
	private final Clock clock;

	public RecommendationStore(NamedParameterJdbcTemplate jdbc, JsonMapper jsonMapper, Clock clock) {
		this.jdbc = jdbc;
		this.jsonMapper = jsonMapper;
		this.clock = clock;
	}

	/**
	 * 추천 1건과 순위별 상품을 한 트랜잭션에 저장하고 추천 ID를 돌려준다.
	 *
	 * @param categoryId 카테고리별 추천이면 그 카테고리, 전체면 null
	 * @param ranked 순위대로 정렬된 결과 (1위가 먼저). 제외 정책을 통과한 상품만
	 */
	@Transactional
	public long save(long userId, Long categoryId, ScoringRule rule, ScoringProfile profile, ExclusionResult exclusion,
			List<CompatResult> ranked) {
		Map<String, Integer> summary = new LinkedHashMap<>();
		exclusion.counts().forEach((reason, count) -> summary.put(reason.name(), count));
		Long id = jdbc.queryForObject("""
				INSERT INTO recommendations (user_id, rule_version_id, category_id, profile_snapshot, excluded_count,
				                             exclusion_summary, created_at)
				VALUES (:userId, :ruleId, :categoryId, CAST(:snapshot AS jsonb), :excluded, CAST(:summary AS jsonb), :now)
				RETURNING id
				""", new MapSqlParameterSource().addValue("userId", userId)
			.addValue("ruleId", rule.id())
			.addValue("categoryId", categoryId)
			.addValue("snapshot", jsonMapper.writeValueAsString(ProfileSnapshot.from(profile)))
			.addValue("excluded", exclusion.excludedCount())
			.addValue("summary", jsonMapper.writeValueAsString(summary))
			.addValue("now", Timestamp.from(clock.instant())), Long.class);

		int rank = 1;
		for (CompatResult result : ranked) {
			jdbc.update("""
					INSERT INTO recommendation_items (recommendation_id, product_id, rank, total_score, badge, score_breakdown)
					VALUES (:id, :productId, :rank, :score, :badge, CAST(:breakdown AS jsonb))
					""", new MapSqlParameterSource().addValue("id", id)
				.addValue("productId", result.productId())
				.addValue("rank", rank++)
				// 정보가 전혀 없어 점수를 못 낸 드문 경우는 0점·확인 필요로 저장한다 (근거에 이유가 남는다)
				.addValue("score", result.totalScore() == null ? 0 : result.totalScore())
				.addValue("badge", result.totalScore() == null ? Badge.CHECK.name() : result.badge().name())
				.addValue("breakdown", jsonMapper.writeValueAsString(BreakdownSnapshot.from(result))));
		}
		deleteOld(userId);
		return id;
	}

	/** 최근 KEEP_PER_USER개만 남기고 지운다 (상품 항목은 CASCADE로 함께 지워진다) */
	private void deleteOld(long userId) {
		jdbc.update("""
				DELETE FROM recommendations
				WHERE user_id = :userId
				  AND id NOT IN (SELECT id FROM recommendations WHERE user_id = :userId
				                 ORDER BY created_at DESC, id DESC LIMIT :keep)
				""", new MapSqlParameterSource().addValue("userId", userId).addValue("keep", KEEP_PER_USER));
	}

	/** 저장된 추천. 본인 것이 아니거나 없으면 비어 있다 (남의 추천은 "없음"과 구분하지 않는다) */
	@Transactional(readOnly = true)
	public Optional<SavedRecommendation> find(long userId, long recommendationId) {
		return load("r.id = :id AND r.user_id = :userId",
				new MapSqlParameterSource().addValue("id", recommendationId).addValue("userId", userId));
	}

	/** 가장 최근 추천 (카테고리별, categoryId가 null이면 전체 추천) */
	@Transactional(readOnly = true)
	public Optional<SavedRecommendation> findLatest(long userId, Long categoryId) {
		return load("r.user_id = :userId AND r.category_id IS NOT DISTINCT FROM :categoryId",
				new MapSqlParameterSource().addValue("userId", userId).addValue("categoryId", categoryId, Types.BIGINT));
	}

	private Optional<SavedRecommendation> load(String where, MapSqlParameterSource params) {
		List<SavedRecommendation> headers = jdbc.query("""
				SELECT r.id, r.rule_version_id, v.version, r.category_id, r.created_at,
				       r.profile_snapshot::text AS snapshot, r.exclusion_summary::text AS summary
				FROM recommendations r JOIN rule_versions v ON v.id = r.rule_version_id
				WHERE %s
				ORDER BY r.created_at DESC, r.id DESC
				LIMIT 1
				""".formatted(where), params,
				(rs, i) -> new SavedRecommendation(rs.getLong("id"), rs.getLong("rule_version_id"), rs.getString("version"),
						(Long) rs.getObject("category_id", Long.class), rs.getTimestamp("created_at").toInstant(),
						jsonMapper.readValue(rs.getString("snapshot"), ProfileSnapshot.class), readSummary(rs.getString("summary")),
						List.of()));
		if (headers.isEmpty()) {
			return Optional.empty();
		}
		SavedRecommendation header = headers.getFirst();
		List<SavedRecommendation.Item> items = jdbc.query("""
				SELECT rank, product_id, total_score, badge, score_breakdown::text AS breakdown
				FROM recommendation_items WHERE recommendation_id = :id ORDER BY rank
				""", new MapSqlParameterSource("id", header.id()),
				(rs, i) -> new SavedRecommendation.Item(rs.getInt("rank"), rs.getLong("product_id"),
						rs.getBigDecimal("total_score").doubleValue(), Badge.valueOf(rs.getString("badge")),
						jsonMapper.readValue(rs.getString("breakdown"), BreakdownSnapshot.class)));
		return Optional.of(new SavedRecommendation(header.id(), header.ruleVersionId(), header.ruleVersion(),
				header.categoryId(), header.createdAt(), header.profile(), header.exclusion(), items));
	}

	/** 제외 내역 JSON → 이유별 개수 (모르는 키는 무시) */
	Map<ExclusionReason, Integer> readSummary(String json) {
		Map<ExclusionReason, Integer> counts = new LinkedHashMap<>();
		Map<?, ?> raw = jsonMapper.readValue(json, Map.class);
		for (ExclusionReason reason : ExclusionReason.values()) {
			Object value = raw.get(reason.name());
			counts.put(reason, value instanceof Number n ? n.intValue() : 0);
		}
		return counts;
	}
}
