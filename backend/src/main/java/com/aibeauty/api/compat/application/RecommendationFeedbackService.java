package com.aibeauty.api.compat.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.compat.domain.FeedbackType;
import com.aibeauty.api.global.api.ResPageDTO;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.product.application.ProductCard;
import com.aibeauty.api.product.application.ProductCardQuery;
import com.aibeauty.api.user.domain.UserRepository;

/**
 * 추천 피드백 "관심 있어요 / 관심 없어요" (FR-REC-06, docs/scoring.md 7장 피드백).
 *
 * - 상품마다 하나만 남는다. 같은 피드백을 다시 남기면 그대로, 반대로 바꾸면 피드백과 시각을 바꾼다.
 * - 피부 정보가 아니라 동의 확인을 하지 않는다. "관심 없어요"는 다음 추천부터 빠진다 (ScoringInputLoader.notInterested).
 * - 추천 결과 ID를 받아, 본인 추천이고 그 안에 이 상품이 있을 때만 그 항목에 연결한다. 추천은 최근 10회분만 남아 화면을 보는 사이 지워졌을 수 있어,
 *   그때는 연결 없이 저장한다.
 */
@Service
public class RecommendationFeedbackService {

	private final NamedParameterJdbcTemplate jdbc;
	private final UserRepository userRepository;
	private final ProductCardQuery productCardQuery;
	private final Clock clock;

	public RecommendationFeedbackService(NamedParameterJdbcTemplate jdbc, UserRepository userRepository,
			ProductCardQuery productCardQuery, Clock clock) {
		this.jdbc = jdbc;
		this.userRepository = userRepository;
		this.productCardQuery = productCardQuery;
		this.clock = clock;
	}

	/** 남기기·바꾸기. 없거나 숨긴 상품이면 NOT_FOUND */
	@Transactional
	public Feedback give(long userId, long productId, FeedbackType feedback, Long recommendationId) {
		if (!userRepository.existsById(userId)) {
			throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
		}
		MapSqlParameterSource params = new MapSqlParameterSource().addValue("userId", userId)
			.addValue("productId", productId)
			.addValue("feedback", feedback.name())
			.addValue("recommendationId", recommendationId, java.sql.Types.BIGINT)
			.addValue("now", Timestamp.from(clock.instant()));
		Integer active = jdbc.queryForObject("SELECT count(*) FROM products WHERE id = :productId AND status = 'ACTIVE'",
				params, Integer.class);
		if (active == null || active == 0) {
			throw new BusinessException(CommonErrorCode.NOT_FOUND, "productId=" + productId);
		}

		params.addValue("linkedItemId", linkableItem(params, recommendationId), java.sql.Types.BIGINT);
		// 같은 피드백이면 WHERE에 걸려 아무것도 바꾸지 않는다 (시각·연결 그대로)
		jdbc.update("""
				INSERT INTO recommendation_feedbacks (user_id, product_id, feedback, recommendation_item_id, created_at)
				VALUES (:userId, :productId, :feedback, :linkedItemId, :now)
				ON CONFLICT (user_id, product_id) DO UPDATE
				SET feedback = EXCLUDED.feedback, recommendation_item_id = EXCLUDED.recommendation_item_id,
				    created_at = EXCLUDED.created_at
				WHERE recommendation_feedbacks.feedback <> EXCLUDED.feedback
				""", params);
		return jdbc.queryForObject("""
				SELECT product_id, feedback, recommendation_item_id, created_at FROM recommendation_feedbacks
				WHERE user_id = :userId AND product_id = :productId
				""", params, (rs, i) -> new Feedback(rs.getLong("product_id"), FeedbackType.valueOf(rs.getString("feedback")),
				(Long) rs.getObject("recommendation_item_id"), rs.getTimestamp("created_at").toInstant()));
	}

	/** 취소. 없어도 결과는 같다 */
	@Transactional
	public void cancel(long userId, long productId) {
		jdbc.update("DELETE FROM recommendation_feedbacks WHERE user_id = :userId AND product_id = :productId",
				new MapSqlParameterSource().addValue("userId", userId).addValue("productId", productId));
	}

	/**
	 * 내 피드백 목록 (최근 것부터, 같으면 상품 ID 큰 것부터). 숨긴 상품은 뺀다.
	 *
	 * @param feedback null이면 둘 다
	 */
	@Transactional(readOnly = true)
	public ResPageDTO<Listed> list(long userId, FeedbackType feedback, int page, int size) {
		List<Feedback> rows = jdbc.query("""
				SELECT f.product_id, f.feedback, f.recommendation_item_id, f.created_at
				FROM recommendation_feedbacks f JOIN products p ON p.id = f.product_id AND p.status = 'ACTIVE'
				WHERE f.user_id = :userId AND (CAST(:feedback AS varchar) IS NULL OR f.feedback = :feedback)
				ORDER BY f.created_at DESC, f.product_id DESC
				LIMIT :limit OFFSET :offset
				""", new MapSqlParameterSource().addValue("userId", userId)
			.addValue("feedback", feedback == null ? null : feedback.name(), java.sql.Types.VARCHAR)
			.addValue("limit", size + 1)
			.addValue("offset", (long) page * size),
				(rs, i) -> new Feedback(rs.getLong("product_id"), FeedbackType.valueOf(rs.getString("feedback")),
						(Long) rs.getObject("recommendation_item_id"), rs.getTimestamp("created_at").toInstant()));
		boolean hasNext = rows.size() > size;
		List<Feedback> pageRows = hasNext ? rows.subList(0, size) : rows;

		Map<Long, ProductCard> cards = productCardQuery.findByIds(pageRows.stream().map(Feedback::productId).toList());
		List<Listed> items = pageRows.stream()
			.map(row -> cards.containsKey(row.productId()) ? new Listed(cards.get(row.productId()), row) : null)
			.filter(Objects::nonNull)
			.toList();
		return new ResPageDTO<>(items, page, size, hasNext);
	}

	/** 상품별 지금 남아 있는 피드백 (추천 응답의 각 항목에 붙인다). 피드백이 없는 상품은 결과에 없다 */
	@Transactional(readOnly = true)
	public Map<Long, FeedbackType> current(long userId, Collection<Long> productIds) {
		if (productIds.isEmpty()) {
			return Map.of();
		}
		Map<Long, FeedbackType> result = new HashMap<>();
		jdbc.query("SELECT product_id, feedback FROM recommendation_feedbacks WHERE user_id = :userId AND product_id IN (:ids)",
				new MapSqlParameterSource().addValue("userId", userId).addValue("ids", productIds),
				rs -> {
					result.put(rs.getLong("product_id"), FeedbackType.valueOf(rs.getString("feedback")));
				});
		return result;
	}

	/** 본인 추천에 이 상품이 있으면 그 항목 ID, 아니면 null */
	private Long linkableItem(MapSqlParameterSource params, Long recommendationId) {
		if (recommendationId == null) {
			return null;
		}
		return jdbc.queryForList("""
				SELECT i.id FROM recommendation_items i JOIN recommendations r ON r.id = i.recommendation_id
				WHERE r.id = :recommendationId AND r.user_id = :userId AND i.product_id = :productId
				""", params, Long.class).stream().findFirst().orElse(null);
	}

	/** @param recommendationItemId 연결된 추천 항목. 없거나 그 추천이 지워졌으면 null */
	public record Feedback(long productId, FeedbackType feedback, Long recommendationItemId, Instant createdAt) {
	}

	public record Listed(ProductCard product, Feedback feedback) {
	}
}
