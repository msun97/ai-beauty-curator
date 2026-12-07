package com.aibeauty.api.bookmark.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.user.domain.UserRepository;

/**
 * 북마크 (FR-SHR-01).
 *
 * - 상품마다 하나만 남는다. 이미 북마크한 상품을 다시 추가하면 그대로 둔다 (저장 시각도 그대로).
 * - 해제는 없어도 결과가 같다.
 * - 피부 정보가 아니라 동의 확인을 하지 않는다.
 */
@Service
public class BookmarkService {

	private final NamedParameterJdbcTemplate jdbc;
	private final UserRepository userRepository;
	private final Clock clock;

	public BookmarkService(NamedParameterJdbcTemplate jdbc, UserRepository userRepository, Clock clock) {
		this.jdbc = jdbc;
		this.userRepository = userRepository;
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

		jdbc.update("""
				INSERT INTO bookmarks (user_id, product_id, created_at) VALUES (:userId, :productId, :now)
				ON CONFLICT (user_id, product_id) DO NOTHING
				""", params);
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

	/** @param createdAt 처음 북마크한 시각 (다시 추가해도 그대로) */
	public record Bookmark(long productId, Instant createdAt) {
	}
}
