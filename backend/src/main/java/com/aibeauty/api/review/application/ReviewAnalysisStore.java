package com.aibeauty.api.review.application;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.review.analysis.ReviewAnalysisResult;
import com.aibeauty.api.review.analysis.ReviewSummaryResult;
import com.aibeauty.api.review.analysis.ReviewTopic;

/**
 * 리뷰 분석 결과 저장. AI 호출은 오래 걸리므로 트랜잭션 밖에서 하고, 결과 저장만 여기서 짧은 트랜잭션으로 한다.
 * <p>
 * 같은 리뷰·같은 프롬프트 버전의 결과는 하나뿐이다 (FR-REV-07). 실패 기록은 나중의 성공으로 덮을 수 있지만, 성공 기록은 덮지 않는다.
 */
@Repository
public class ReviewAnalysisStore {

	static final int MAX_ERROR_MESSAGE = 500;

	private static final String UPSERT_ANALYSIS = """
			INSERT INTO review_analyses (review_id, prompt_version, model_name, sentiment, status, error_message, analyzed_at)
			VALUES (?, ?, ?, ?, ?, ?, ?)
			ON CONFLICT (review_id, prompt_version) DO UPDATE
			    SET model_name = EXCLUDED.model_name, sentiment = EXCLUDED.sentiment, status = EXCLUDED.status,
			        error_message = EXCLUDED.error_message, analyzed_at = EXCLUDED.analyzed_at
			    WHERE review_analyses.status = 'FAILED'
			RETURNING id
			""";

	/** 집계에 0건인 주제도 넣기 위한 주제 목록 (VALUES ('MOISTURE'), ('TEXTURE'), ...) */
	private static final String TOPIC_VALUES = Arrays.stream(ReviewTopic.values())
		.map(topic -> "('" + topic.name() + "')")
		.collect(Collectors.joining(", "));

	private final JdbcTemplate jdbc;
	private final NamedParameterJdbcTemplate named;

	public ReviewAnalysisStore(JdbcTemplate jdbc, NamedParameterJdbcTemplate named) {
		this.jdbc = jdbc;
		this.named = named;
	}

	/** 분석 대기 리뷰 (오래된 것부터) */
	public record PendingReview(long id, String content) {
	}

	public List<PendingReview> findPending(int limit) {
		return jdbc.query("SELECT id, content FROM reviews WHERE analysis_status = 'PENDING' AND NOT hidden ORDER BY id LIMIT ?",
				(rs, i) -> new PendingReview(rs.getLong("id"), rs.getString("content")), limit);
	}

	/** 개인정보를 가릴 수 없어 분석에서 뺀 리뷰 (FR-REV-06) */
	@Transactional
	public void markExcluded(Collection<Long> reviewIds) {
		if (!reviewIds.isEmpty()) {
			named.update("UPDATE reviews SET analysis_status = 'EXCLUDED' WHERE id IN (:ids)",
					new MapSqlParameterSource("ids", reviewIds));
		}
	}

	@Transactional
	public void saveSuccess(List<ReviewAnalysisResult> results, String promptVersion, String model, Instant analyzedAt) {
		for (ReviewAnalysisResult result : results) {
			List<Long> ids = jdbc.query(UPSERT_ANALYSIS, (rs, i) -> rs.getLong(1), result.reviewId(), promptVersion,
					model, result.sentiment().name(), "SUCCESS", null, Timestamp.from(analyzedAt));
			// 비어 있으면 이미 성공한 결과가 있다: 그대로 둔다
			if (!ids.isEmpty()) {
				long analysisId = ids.getFirst();
				for (ReviewAnalysisResult.TopicMention topic : result.topics()) {
					jdbc.update(
							"INSERT INTO review_analysis_topics (analysis_id, topic, sentiment, evidence_sentence) VALUES (?, ?, ?, ?)",
							analysisId, topic.topic().name(), topic.sentiment().name(), topic.evidence());
				}
				for (ReviewAnalysisResult.ConcernMention concern : result.concerns()) {
					jdbc.update("""
							INSERT INTO review_analysis_concerns (analysis_id, concern_id, sentiment)
							VALUES (?, (SELECT id FROM skin_concerns WHERE code = ?), ?)
							""", analysisId, concern.concernCode(), concern.sentiment().name());
				}
			}
			jdbc.update("UPDATE reviews SET analysis_status = 'DONE' WHERE id = ?", result.reviewId());
		}
	}

	/** 끝내 분석하지 못한 리뷰. 사유에는 리뷰 원문이 없다 */
	@Transactional
	public void saveFailure(long reviewId, String reason, String promptVersion, String model, Instant analyzedAt) {
		String message = reason.length() > MAX_ERROR_MESSAGE ? reason.substring(0, MAX_ERROR_MESSAGE) : reason;
		jdbc.query(UPSERT_ANALYSIS, (rs, i) -> rs.getLong(1), reviewId, promptVersion, model, null, "FAILED", message,
				Timestamp.from(analyzedAt));
		jdbc.update("UPDATE reviews SET analysis_status = 'FAILED' WHERE id = ? AND analysis_status <> 'DONE'", reviewId);
	}

	/** 분석 상태별 리뷰 수 (관리자 확인용) */
	public record StatusCounts(long pending, long done, long failed, long excluded) {
	}

	public StatusCounts countByStatus() {
		return jdbc.queryForObject("""
				SELECT count(*) FILTER (WHERE analysis_status = 'PENDING')  AS pending,
				       count(*) FILTER (WHERE analysis_status = 'DONE')     AS done,
				       count(*) FILTER (WHERE analysis_status = 'FAILED')   AS failed,
				       count(*) FILTER (WHERE analysis_status = 'EXCLUDED') AS excluded
				FROM reviews
				""", (rs, i) -> new StatusCounts(rs.getLong("pending"), rs.getLong("done"), rs.getLong("failed"),
				rs.getLong("excluded")));
	}

	/** 분석에 실패한 리뷰를 모두 대기로 돌린다 (FR-ADM-07 재분석). 실패 기록은 다음 성공이 덮는다 */
	@Transactional
	public int requeueFailed() {
		return jdbc.update("UPDATE reviews SET analysis_status = 'PENDING' WHERE analysis_status = 'FAILED'");
	}

	/** 요약 입력: 분석 리뷰의 근거 문장 한 줄 */
	public record AnalyzedMention(long reviewId, LocalDate writtenAt, String topic, String sentiment,
			String evidence) {
	}

	/**
	 * 상품의 최근 분석 리뷰(근거 문장이 있는 것) 중 최대 limit건의 근거 문장. 리뷰 순서는 최신순이다.
	 */
	public List<AnalyzedMention> findMentionsForSummary(long productId, String analysisPromptVersion, int limit) {
		return jdbc.query("""
				WITH latest AS (
				    SELECT r.id, r.written_at, a.id AS analysis_id
				    FROM reviews r
				    JOIN review_analyses a ON a.review_id = r.id AND a.prompt_version = ? AND a.status = 'SUCCESS'
				    WHERE r.product_id = ? AND r.analysis_status = 'DONE' AND NOT r.hidden
				      AND EXISTS (SELECT 1 FROM review_analysis_topics t WHERE t.analysis_id = a.id)
				    ORDER BY r.written_at DESC NULLS LAST, r.id DESC
				    LIMIT ?
				)
				SELECT l.id, l.written_at, t.topic, t.sentiment, t.evidence_sentence
				FROM latest l
				JOIN review_analysis_topics t ON t.analysis_id = l.analysis_id
				WHERE t.evidence_sentence IS NOT NULL
				ORDER BY l.written_at DESC NULLS LAST, l.id DESC, t.id
				""", (rs, i) -> {
			Date writtenAt = rs.getDate("written_at");
			return new AnalyzedMention(rs.getLong("id"), writtenAt == null ? null : writtenAt.toLocalDate(),
					rs.getString("topic"), rs.getString("sentiment"), rs.getString("evidence_sentence"));
		}, analysisPromptVersion, productId, limit);
	}

	/**
	 * 요약을 새로 만들어야 하는 상품: 마지막 요약 시도(성공·실패 모두) 뒤에 분석이 끝난 리뷰가 있는 상품. 요약을 시도한 적 없으면 분석된 리뷰가 있기만 하면 된다.
	 * 실패한 요약은 새 리뷰가 분석될 때까지 다시 시도하지 않는다 (같은 입력으로 비용만 반복되지 않게).
	 * 관리자가 마지막 요약 뒤에 리뷰를 숨기거나 되돌렸어도 다시 만든다 (FR-ADM-05: 숨긴 리뷰가 요약 근거에 남지 않게).
	 */
	public List<Long> findProductsNeedingSummary(String analysisPromptVersion, String summaryPromptVersion) {
		return jdbc.queryForList("""
				SELECT DISTINCT r.product_id
				FROM reviews r
				JOIN review_analyses a ON a.review_id = r.id AND a.prompt_version = ? AND a.status = 'SUCCESS'
				CROSS JOIN LATERAL (SELECT COALESCE(max(s.analyzed_at), '-infinity'::timestamptz) AS at
				                    FROM product_review_summaries s
				                    WHERE s.product_id = r.product_id AND s.prompt_version = ?) last
				WHERE r.analysis_status = 'DONE' AND NOT r.hidden
				  AND (a.analyzed_at > last.at
				       OR EXISTS (SELECT 1 FROM reviews h
				                  WHERE h.product_id = r.product_id AND h.visibility_changed_at > last.at))
				ORDER BY r.product_id
				""", Long.class, analysisPromptVersion, summaryPromptVersion);
	}

	/**
	 * 마지막 요약 시도가 실패한 상품 (FR-ADM-07 재분석). 주기 실행은 새 리뷰가 분석될 때까지 이 상품을 다시 요약하지 않으므로, 관리자가 재분석을 요청할 때
	 * 함께 다시 시도한다.
	 */
	public List<Long> findProductsWithFailedSummary(String summaryPromptVersion) {
		return jdbc.queryForList("""
				SELECT product_id
				FROM (SELECT DISTINCT ON (product_id) product_id, status
				      FROM product_review_summaries
				      WHERE prompt_version = ?
				      ORDER BY product_id, analyzed_at DESC, id DESC) latest
				WHERE status = 'FAILED'
				ORDER BY product_id
				""", Long.class, summaryPromptVersion);
	}

	/** 요약 메타 정보: 분석 범위 (FR-REV-04) */
	public record SummaryScope(long productId, int reviewCount, LocalDate periodStart, LocalDate periodEnd,
			String promptVersion, String model, Instant analyzedAt) {
	}

	/** 새 요약을 현재 요약으로 저장한다. 기존 현재 요약은 이력으로 남긴다 */
	@Transactional
	public long saveSummary(SummaryScope scope, ReviewSummaryResult summary) {
		jdbc.update("UPDATE product_review_summaries SET is_current = false WHERE product_id = ? AND is_current",
				scope.productId());
		long summaryId = insertSummary(scope, "SUCCESS", true);
		short lineNo = 1;
		for (ReviewSummaryResult.Line line : summary.lines()) {
			long lineId = jdbc.queryForObject(
					"INSERT INTO review_summary_lines (summary_id, line_no, content) VALUES (?, ?, ?) RETURNING id",
					Long.class, summaryId, lineNo++, line.text());
			for (ReviewSummaryResult.Evidence evidence : line.evidences()) {
				jdbc.update("INSERT INTO review_summary_evidences (summary_line_id, review_id, sentence) VALUES (?, ?, ?)",
						lineId, evidence.reviewId(), evidence.sentence());
			}
		}
		return summaryId;
	}

	/** 요약 실패 기록. 현재 요약은 그대로 둔다 (FR-REV-05: 다른 정보는 정상 표시) */
	@Transactional
	public void saveFailedSummary(SummaryScope scope) {
		insertSummary(scope, "FAILED", false);
	}

	private long insertSummary(SummaryScope scope, String status, boolean current) {
		return jdbc.queryForObject("""
				INSERT INTO product_review_summaries (product_id, prompt_version, model_name, analyzed_review_count,
				                                      review_period_start, review_period_end, status, is_current, analyzed_at)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
				RETURNING id
				""", Long.class, scope.productId(), scope.promptVersion(), scope.model(), scope.reviewCount(),
				scope.periodStart() == null ? null : Date.valueOf(scope.periodStart()),
				scope.periodEnd() == null ? null : Date.valueOf(scope.periodEnd()), status, current,
				Timestamp.from(scope.analyzedAt()));
	}

	/**
	 * 주제별 경향 집계(비교 화면용 캐시, FR-CMP-02)를 다시 세야 하는 상품: 마지막 집계 뒤에 분석이 끝난 리뷰가 있는 상품.
	 * 집계한 적 없으면 분석된 리뷰가 있기만 하면 된다. 집계는 주제 6개를 0건까지 모두 넣어, 한 번 센 상품은 새 분석 전까지 다시 세지 않는다.
	 * 관리자가 마지막 집계 뒤에 리뷰를 숨기거나 되돌렸어도 다시 센다 (FR-ADM-05).
	 */
	public List<Long> findProductsNeedingStats(String analysisPromptVersion) {
		return jdbc.queryForList("""
				SELECT DISTINCT r.product_id
				FROM reviews r
				JOIN review_analyses a ON a.review_id = r.id AND a.prompt_version = ? AND a.status = 'SUCCESS'
				CROSS JOIN LATERAL (SELECT COALESCE(max(st.updated_at), '-infinity'::timestamptz) AS at
				                    FROM product_review_stats st
				                    WHERE st.product_id = r.product_id) last
				WHERE r.analysis_status = 'DONE'
				  AND (a.analyzed_at > last.at
				       OR EXISTS (SELECT 1 FROM reviews h
				                  WHERE h.product_id = r.product_id AND h.visibility_changed_at > last.at))
				ORDER BY r.product_id
				""", Long.class, analysisPromptVersion);
	}

	/**
	 * 상품의 주제별 긍정·중립·부정 리뷰 수를 다시 센다. 한 리뷰가 같은 주제·감성을 여러 번 말해도 1건이다.
	 * 지금 분석 프롬프트 버전으로 성공한 분석만 센다.
	 */
	@Transactional
	public void refreshReviewStats(long productId, String analysisPromptVersion, Instant updatedAt) {
		jdbc.update("DELETE FROM product_review_stats WHERE product_id = ?", productId);
		jdbc.update("""
				INSERT INTO product_review_stats (product_id, topic, positive_count, neutral_count, negative_count, updated_at)
				SELECT ?, t.topic,
				       count(DISTINCT m.review_id) FILTER (WHERE m.sentiment = 'POSITIVE'),
				       count(DISTINCT m.review_id) FILTER (WHERE m.sentiment = 'NEUTRAL'),
				       count(DISTINCT m.review_id) FILTER (WHERE m.sentiment = 'NEGATIVE'),
				       ?
				FROM (VALUES %s) AS t(topic)
				LEFT JOIN (SELECT r.id AS review_id, rt.topic, rt.sentiment
				           FROM reviews r
				           JOIN review_analyses a ON a.review_id = r.id AND a.prompt_version = ? AND a.status = 'SUCCESS'
				           JOIN review_analysis_topics rt ON rt.analysis_id = a.id
				           WHERE r.product_id = ? AND r.analysis_status = 'DONE' AND NOT r.hidden) m ON m.topic = t.topic
				GROUP BY t.topic
				""".formatted(TOPIC_VALUES), productId, Timestamp.from(updatedAt), analysisPromptVersion, productId);
	}
}
