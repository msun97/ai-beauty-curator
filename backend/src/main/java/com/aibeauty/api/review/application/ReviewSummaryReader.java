package com.aibeauty.api.review.application;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.aibeauty.api.review.api.dto.ResReviewSummaryDTO;
import com.aibeauty.api.review.api.dto.ResReviewSummaryDTO.EvidenceDTO;
import com.aibeauty.api.review.api.dto.ResReviewSummaryDTO.LineDTO;
import com.aibeauty.api.review.api.dto.ResReviewSummaryDTO.ScopeDTO;

/** 리뷰 요약 조회 (FR-REV-03, 04, 05). 요약을 만드는 쪽(ReviewAnalysisStore)과 나눠 읽기만 한다 */
@Repository
public class ReviewSummaryReader {

	private final JdbcTemplate jdbc;

	public ReviewSummaryReader(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** 상품의 현재 요약. 근거 문장마다 그 리뷰의 작성일과 출처를 붙인다 */
	public Optional<ResReviewSummaryDTO> findCurrent(long productId) {
		List<Long> ids = jdbc.queryForList(
				"SELECT id FROM product_review_summaries WHERE product_id = ? AND is_current AND status = 'SUCCESS'",
				Long.class, productId);
		if (ids.isEmpty()) {
			return Optional.empty();
		}
		long summaryId = ids.getFirst();
		ScopeDTO scope = jdbc.queryForObject("""
				SELECT analyzed_review_count, review_period_start, review_period_end, analyzed_at
				FROM product_review_summaries WHERE id = ?
				""", (rs, i) -> new ScopeDTO(rs.getInt("analyzed_review_count"), toLocalDate(rs.getDate("review_period_start")),
				toLocalDate(rs.getDate("review_period_end")), rs.getTimestamp("analyzed_at").toInstant()), summaryId);
		return Optional.of(ResReviewSummaryDTO.ready(findLines(summaryId), scope));
	}

	private List<LineDTO> findLines(long summaryId) {
		record Row(int lineNo, String content, EvidenceDTO evidence) {
		}
		List<Row> rows = jdbc.query("""
				SELECT l.line_no, l.content, e.review_id, e.sentence, r.written_at, d.name AS source_name
				FROM review_summary_lines l
				-- 관리자가 숨긴 리뷰의 근거 문장은 보여주지 않는다 (FR-ADM-05). 요약은 다음 분석 실행 때 다시 만든다
				LEFT JOIN review_summary_evidences e ON e.summary_line_id = l.id
				    AND NOT EXISTS (SELECT 1 FROM reviews h WHERE h.id = e.review_id AND h.hidden)
				LEFT JOIN reviews r ON r.id = e.review_id
				LEFT JOIN data_sources d ON d.id = r.data_source_id
				WHERE l.summary_id = ?
				ORDER BY l.line_no, e.id
				""", (rs, i) -> {
			long reviewId = rs.getLong("review_id");
			EvidenceDTO evidence = rs.wasNull() ? null
					: new EvidenceDTO(reviewId, rs.getString("sentence"), toLocalDate(rs.getDate("written_at")),
							rs.getString("source_name"));
			return new Row(rs.getInt("line_no"), rs.getString("content"), evidence);
		}, summaryId);

		Map<Integer, String> contents = new LinkedHashMap<>();
		Map<Integer, List<EvidenceDTO>> evidences = new LinkedHashMap<>();
		for (Row row : rows) {
			contents.putIfAbsent(row.lineNo(), row.content());
			List<EvidenceDTO> list = evidences.computeIfAbsent(row.lineNo(), no -> new ArrayList<>());
			if (row.evidence() != null) {
				list.add(row.evidence());
			}
		}
		return contents.entrySet()
			.stream()
			.map(e -> new LineDTO(e.getKey(), e.getValue(), evidences.get(e.getKey())))
			.toList();
	}

	/** 요약을 시도했다가 실패한 적이 있는지 */
	public boolean hasFailedAttempt(long productId) {
		return Boolean.TRUE.equals(jdbc.queryForObject(
				"SELECT EXISTS (SELECT 1 FROM product_review_summaries WHERE product_id = ? AND status = 'FAILED')",
				Boolean.class, productId));
	}

	/**
	 * 요약에 쓸 수 있는 분석 리뷰 수: 그 분석 프롬프트 버전으로 성공했고 근거 문장이 하나라도 있는 리뷰.
	 * ReviewAnalysisStore.findMentionsForSummary와 같은 조건이다.
	 */
	public int countSummarizableReviews(long productId, String analysisPromptVersion) {
		Integer count = jdbc.queryForObject("""
				SELECT count(*)
				FROM reviews r
				JOIN review_analyses a ON a.review_id = r.id AND a.prompt_version = ? AND a.status = 'SUCCESS'
				WHERE r.product_id = ? AND r.analysis_status = 'DONE' AND NOT r.hidden
				  AND EXISTS (SELECT 1 FROM review_analysis_topics t
				              WHERE t.analysis_id = a.id AND t.evidence_sentence IS NOT NULL)
				""", Integer.class, analysisPromptVersion, productId);
		return count == null ? 0 : count;
	}

	private static LocalDate toLocalDate(Date date) {
		return date == null ? null : date.toLocalDate();
	}
}
