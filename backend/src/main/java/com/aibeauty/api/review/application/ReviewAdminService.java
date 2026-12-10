package com.aibeauty.api.review.application;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.global.api.ResPageDTO;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;

/**
 * 관리자 리뷰 관리 (FR-ADM-05): 목록 조회와 숨김.
 * 숨긴 리뷰는 상품 리뷰 목록·AI 분석·요약 근거·주제별 집계에서 빠지고, 다음 분석 실행 때 요약·집계를 다시 만든다.
 */
@Service
public class ReviewAdminService {

	public static final int MAX_PAGE_SIZE = 50;

	/** 관리자 목록의 리뷰 한 건 */
	public record AdminReview(long id, long productId, String brandName, String productName, String sourceName,
			String content, Short rating, String reviewerSkinType, LocalDate writtenAt, String analysisStatus,
			boolean hidden) {
	}

	/**
	 * @param productId 이 상품의 리뷰만 (null이면 전체)
	 * @param query 리뷰 내용·상품명·브랜드에 들어간 글자 (null이면 전체)
	 * @param hidden 숨김 여부로 거르기 (null이면 전체)
	 */
	public record Filter(Long productId, String query, Boolean hidden) {
	}

	private final NamedParameterJdbcTemplate jdbc;
	private final Clock clock;

	public ReviewAdminService(NamedParameterJdbcTemplate jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	/** 최근 등록한 리뷰부터. 전체 개수는 세지 않는다 */
	@Transactional(readOnly = true)
	public ResPageDTO<AdminReview> list(Filter filter, int page, int size) {
		String query = filter.query() == null || filter.query().isBlank() ? null : "%" + filter.query().strip() + "%";
		MapSqlParameterSource params = new MapSqlParameterSource()
			.addValue("productId", filter.productId())
			.addValue("query", query)
			.addValue("hidden", filter.hidden())
			.addValue("limit", size + 1)
			.addValue("offset", (long) page * size);
		List<AdminReview> rows = jdbc.query("""
				SELECT r.id, r.product_id, b.name AS brand_name, p.name AS product_name, d.name AS source_name,
				       r.content, r.rating, r.reviewer_skin_type, r.written_at, r.analysis_status, r.hidden
				FROM reviews r
				JOIN products p ON p.id = r.product_id
				JOIN brands b ON b.id = p.brand_id
				JOIN data_sources d ON d.id = r.data_source_id
				WHERE (CAST(:productId AS bigint) IS NULL OR r.product_id = :productId)
				  AND (CAST(:hidden AS boolean) IS NULL OR r.hidden = :hidden)
				  AND (CAST(:query AS text) IS NULL OR r.content ILIKE :query OR p.name ILIKE :query OR b.name ILIKE :query)
				ORDER BY r.id DESC
				LIMIT :limit OFFSET :offset
				""", params, (rs, i) -> {
			Date writtenAt = rs.getDate("written_at");
			short rating = rs.getShort("rating");
			Short nullableRating = rs.wasNull() ? null : rating;
			return new AdminReview(rs.getLong("id"), rs.getLong("product_id"), rs.getString("brand_name"),
					rs.getString("product_name"), rs.getString("source_name"), rs.getString("content"),
					nullableRating, rs.getString("reviewer_skin_type"),
					writtenAt == null ? null : writtenAt.toLocalDate(), rs.getString("analysis_status"),
					rs.getBoolean("hidden"));
		});
		boolean hasNext = rows.size() > size;
		return new ResPageDTO<>(hasNext ? rows.subList(0, size) : rows, page, size, hasNext);
	}

	/** 리뷰를 숨기거나 다시 보이게 한다. 이미 그 상태면 아무것도 바꾸지 않는다 */
	@Transactional
	public void changeVisibility(long reviewId, boolean hidden) {
		int updated = jdbc.update("""
				UPDATE reviews SET hidden = :hidden, visibility_changed_at = :now
				WHERE id = :id AND hidden <> :hidden
				""", new MapSqlParameterSource()
			.addValue("id", reviewId)
			.addValue("hidden", hidden)
			.addValue("now", Timestamp.from(clock.instant())));
		if (updated == 0 && !exists(reviewId)) {
			throw new BusinessException(CommonErrorCode.NOT_FOUND, "reviewId=" + reviewId);
		}
	}

	private boolean exists(long reviewId) {
		return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM reviews WHERE id = :id)",
				new MapSqlParameterSource("id", reviewId), Boolean.class));
	}
}
