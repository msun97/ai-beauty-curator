package com.aibeauty.api.compare.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.compare.domain.CompareErrorCode;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.product.application.ProductCard;
import com.aibeauty.api.product.application.ProductCardQuery;
import com.aibeauty.api.trend.action.ProductActionRecorder;
import com.aibeauty.api.trend.action.ProductActionRecorder.ActionType;
import com.aibeauty.api.user.domain.UserRepository;

/**
 * 회원의 비교 목록 (FR-CMP-01). 비회원 목록은 브라우저에 있고 서버에 저장하지 않는다.
 *
 * - 최대 3개. 동시에 담아도 넘지 않게 회원 행을 잠그고 센다.
 * - 이미 담긴 상품을 다시 담으면 그대로 둔다 (담은 시각도 그대로).
 * - 담은 뒤 숨겨진 상품은 목록에서 빠지고, 다음에 담을 때 지워 자리를 비운다.
 * - 카테고리가 달라도 담는다. 목록의 mixedCategory로 화면이 안내 문구를 띄운다.
 * - 새로 담으면(옮기기 포함) 트렌드용 행동(COMPARE)을 남긴다. 빼기는 남기지 않는다.
 */
@Service
public class CompareListService {

	public static final int MAX_ITEMS = 3;

	private final NamedParameterJdbcTemplate jdbc;
	private final UserRepository userRepository;
	private final ProductCardQuery productCardQuery;
	private final ProductActionRecorder actionRecorder;
	private final Clock clock;

	public CompareListService(NamedParameterJdbcTemplate jdbc, UserRepository userRepository,
			ProductCardQuery productCardQuery, ProductActionRecorder actionRecorder, Clock clock) {
		this.jdbc = jdbc;
		this.userRepository = userRepository;
		this.productCardQuery = productCardQuery;
		this.actionRecorder = actionRecorder;
		this.clock = clock;
	}

	/** 담은 순서대로 (비교 화면의 열 순서) */
	@Transactional(readOnly = true)
	public CompareList list(long userId) {
		List<Row> rows = jdbc.query("""
				SELECT c.product_id, c.added_at
				FROM compare_items c JOIN products p ON p.id = c.product_id AND p.status = 'ACTIVE'
				WHERE c.user_id = :userId
				ORDER BY c.added_at, c.product_id
				""", new MapSqlParameterSource("userId", userId),
				(rs, i) -> new Row(rs.getLong("product_id"), rs.getTimestamp("added_at").toInstant()));
		Map<Long, ProductCard> cards = productCardQuery.findByIds(rows.stream().map(Row::productId).toList());
		List<Item> items = rows.stream()
			.map(row -> cards.containsKey(row.productId()) ? new Item(cards.get(row.productId()), row.addedAt()) : null)
			.filter(Objects::nonNull)
			.toList();
		return new CompareList(items);
	}

	/** 담기. 없거나 숨긴 상품이면 NOT_FOUND, 이미 3개면 COMPARE_LIMIT_EXCEEDED */
	@Transactional
	public CompareList add(long userId, long productId) {
		lockUser(userId);
		requireActive(productId);
		removeHidden(userId);
		if (!contains(userId, productId)) {
			if (count(userId) >= MAX_ITEMS) {
				throw BusinessException.withArgs(CompareErrorCode.COMPARE_LIMIT_EXCEEDED, MAX_ITEMS);
			}
			insert(userId, productId, clock.instant());
		}
		return list(userId);
	}

	/**
	 * 로그인 직후 브라우저에 있던 비회원 목록을 계정으로 옮긴다.
	 * 계정에 이미 담긴 상품을 먼저 두고, 남은 자리만큼 비회원 목록 순서대로 채운다.
	 * 이미 담긴 상품은 건너뛰고, 없거나 숨긴 상품·자리가 없어 못 담은 상품은 notAdded로 돌려준다.
	 * 같은 시각에 여러 개를 넣으므로 비회원 목록 순서를 지키도록 1마이크로초씩 늦춘다.
	 */
	@Transactional
	public MergeResult merge(long userId, List<Long> guestProductIds) {
		lockUser(userId);
		removeHidden(userId);
		int free = MAX_ITEMS - count(userId);
		Instant now = clock.instant();
		List<Long> notAdded = new ArrayList<>();
		int added = 0;
		for (long productId : new LinkedHashSet<>(guestProductIds)) {
			if (contains(userId, productId)) {
				continue;
			}
			if (added >= free || !isActive(productId)) {
				notAdded.add(productId);
				continue;
			}
			insert(userId, productId, now.plusNanos(1_000L * added));
			added++;
		}
		return new MergeResult(list(userId), notAdded);
	}

	/** 빼기. 없어도 결과는 같다 */
	@Transactional
	public void remove(long userId, long productId) {
		jdbc.update("DELETE FROM compare_items WHERE user_id = :userId AND product_id = :productId",
				new MapSqlParameterSource().addValue("userId", userId).addValue("productId", productId));
	}

	private void lockUser(long userId) {
		userRepository.findByIdForUpdate(userId).orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
	}

	private void requireActive(long productId) {
		if (!isActive(productId)) {
			throw new BusinessException(CommonErrorCode.NOT_FOUND, "productId=" + productId);
		}
	}

	private boolean isActive(long productId) {
		Integer active = jdbc.queryForObject("SELECT count(*) FROM products WHERE id = :productId AND status = 'ACTIVE'",
				new MapSqlParameterSource("productId", productId), Integer.class);
		return active != null && active > 0;
	}

	private void removeHidden(long userId) {
		jdbc.update("""
				DELETE FROM compare_items c USING products p
				WHERE c.user_id = :userId AND p.id = c.product_id AND p.status <> 'ACTIVE'
				""", new MapSqlParameterSource("userId", userId));
	}

	private boolean contains(long userId, long productId) {
		Integer found = jdbc.queryForObject(
				"SELECT count(*) FROM compare_items WHERE user_id = :userId AND product_id = :productId",
				new MapSqlParameterSource().addValue("userId", userId).addValue("productId", productId), Integer.class);
		return found != null && found > 0;
	}

	private int count(long userId) {
		Integer count = jdbc.queryForObject("SELECT count(*) FROM compare_items WHERE user_id = :userId",
				new MapSqlParameterSource("userId", userId), Integer.class);
		return count == null ? 0 : count;
	}

	private void insert(long userId, long productId, Instant addedAt) {
		jdbc.update("INSERT INTO compare_items (user_id, product_id, added_at) VALUES (:userId, :productId, :now)",
				new MapSqlParameterSource().addValue("userId", userId)
					.addValue("productId", productId)
					.addValue("now", Timestamp.from(addedAt)));
		actionRecorder.record(userId, productId, ActionType.COMPARE);
	}

	private record Row(long productId, Instant addedAt) {
	}

	public record Item(ProductCard product, Instant addedAt) {
	}

	/** @param notAdded 없거나 숨긴 상품, 자리가 없어 못 담은 상품 (보낸 순서대로) */
	public record MergeResult(CompareList list, List<Long> notAdded) {
	}

	/** @param items 담은 순서대로 */
	public record CompareList(List<Item> items) {

		/** 카테고리가 다른 상품이 섞여 있는지. 화면이 "다른 카테고리 상품은 비교가 정확하지 않을 수 있어요" 같은 안내를 띄운다 */
		public boolean mixedCategory() {
			return items.stream().map(item -> item.product().categoryCode()).distinct().count() > 1;
		}
	}
}
