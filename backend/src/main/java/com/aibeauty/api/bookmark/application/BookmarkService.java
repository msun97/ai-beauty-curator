package com.aibeauty.api.bookmark.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.global.api.ResPageDTO;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.product.application.ProductCard;
import com.aibeauty.api.product.application.ProductCardQuery;
import com.aibeauty.api.trend.action.ProductActionRecorder;
import com.aibeauty.api.trend.action.ProductActionRecorder.ActionType;
import com.aibeauty.api.user.domain.UserRepository;

/**
 * 북마크 (FR-SHR-01).
 *
 * - 상품마다 하나만 남는다. 이미 북마크한 상품을 다시 추가하면 그대로 둔다 (저장 시각도 그대로).
 * - 해제는 없어도 결과가 같다.
 * - 피부 정보가 아니라 동의 확인을 하지 않는다.
 * - 새로 북마크하면 트렌드용 행동(BOOKMARK)을 남긴다. 해제는 남기지 않는다.
 */
@Service
public class BookmarkService {

	private final NamedParameterJdbcTemplate jdbc;
	private final UserRepository userRepository;
	private final ProductCardQuery productCardQuery;
	private final ProductActionRecorder actionRecorder;
	private final Clock clock;

	public BookmarkService(NamedParameterJdbcTemplate jdbc, UserRepository userRepository,
			ProductCardQuery productCardQuery, ProductActionRecorder actionRecorder, Clock clock) {
		this.jdbc = jdbc;
		this.userRepository = userRepository;
		this.productCardQuery = productCardQuery;
		this.actionRecorder = actionRecorder;
		this.clock = clock;
	}

	/** 추가. 없거나 숨긴 상품이면 NOT_FOUND */
	@Transactional
	public Bookmark add(long userId, long productId) {
		if (!userRepository.existsById(userId)) {
			throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
		}
		MapSqlParameterSource params = new MapSqlParameterSource().addValue("userId", userId)
			.addValue("productId", productId)
			.addValue("now", Timestamp.from(clock.instant()));
		Integer active = jdbc.queryForObject("SELECT count(*) FROM products WHERE id = :productId AND status = 'ACTIVE'",
				params, Integer.class);
		if (active == null || active == 0) {
			throw new BusinessException(CommonErrorCode.NOT_FOUND, "productId=" + productId);
		}

		int inserted = jdbc.update("""
				INSERT INTO bookmarks (user_id, product_id, created_at) VALUES (:userId, :productId, :now)
				ON CONFLICT (user_id, product_id) DO NOTHING
				""", params);
		if (inserted > 0) {
			actionRecorder.record(userId, productId, ActionType.BOOKMARK);
		}
		return jdbc.queryForObject(
				"SELECT product_id, created_at FROM bookmarks WHERE user_id = :userId AND product_id = :productId", params,
				(rs, i) -> new Bookmark(rs.getLong("product_id"), rs.getTimestamp("created_at").toInstant()));
	}

	/** 해제. 없어도 결과는 같다 */
	@Transactional
	public void remove(long userId, long productId) {
		jdbc.update("DELETE FROM bookmarks WHERE user_id = :userId AND product_id = :productId",
				new MapSqlParameterSource().addValue("userId", userId).addValue("productId", productId));
	}

	/** 내 북마크 목록 (최근 저장순, 같으면 상품 ID 큰 것부터). 숨긴 상품은 뺀다 */
	@Transactional(readOnly = true)
	public ResPageDTO<Listed> list(long userId, int page, int size) {
		List<Bookmark> rows = jdbc.query("""
				SELECT b.product_id, b.created_at
				FROM bookmarks b JOIN products p ON p.id = b.product_id AND p.status = 'ACTIVE'
				WHERE b.user_id = :userId
				ORDER BY b.created_at DESC, b.product_id DESC
				LIMIT :limit OFFSET :offset
				""", new MapSqlParameterSource().addValue("userId", userId)
			.addValue("limit", size + 1)
			.addValue("offset", (long) page * size),
				(rs, i) -> new Bookmark(rs.getLong("product_id"), rs.getTimestamp("created_at").toInstant()));
		boolean hasNext = rows.size() > size;
		List<Bookmark> pageRows = hasNext ? rows.subList(0, size) : rows;

		Map<Long, ProductCard> cards = productCardQuery.findByIds(pageRows.stream().map(Bookmark::productId).toList());
		List<Listed> items = pageRows.stream()
			.map(row -> cards.containsKey(row.productId()) ? new Listed(cards.get(row.productId()), row) : null)
			.filter(Objects::nonNull)
			.toList();
		return new ResPageDTO<>(items, page, size, hasNext);
	}

	/** 한 번에 물어볼 수 있는 상품 수 (목록 한 페이지 크기와 같다) */
	public static final int MAX_STATUS_IDS = 50;

	/**
	 * 물어본 상품 중 내가 북마크한 상품 (상품 상세의 북마크 버튼, 목록 카드의 저장 표시).
	 * 물어본 순서대로, 중복 없이. 숨긴 상품은 목록처럼 뺀다. 1~50개가 아니면 INVALID_INPUT
	 */
	@Transactional(readOnly = true)
	public List<Long> bookmarkedIds(long userId, Collection<Long> productIds) {
		List<Long> ids = productIds.stream().distinct().toList();
		if (ids.isEmpty() || ids.size() > MAX_STATUS_IDS) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "productIds size=" + ids.size());
		}
		HashSet<Long> found = new HashSet<>(jdbc.queryForList("""
				SELECT b.product_id
				FROM bookmarks b JOIN products p ON p.id = b.product_id AND p.status = 'ACTIVE'
				WHERE b.user_id = :userId AND b.product_id IN (:ids)
				""", new MapSqlParameterSource().addValue("userId", userId).addValue("ids", ids), Long.class));
		return ids.stream().filter(found::contains).toList();
	}

	/** @param createdAt 처음 북마크한 시각 (다시 추가해도 그대로) */
	public record Bookmark(long productId, Instant createdAt) {
	}

	public record Listed(ProductCard product, Bookmark bookmark) {
	}
}
