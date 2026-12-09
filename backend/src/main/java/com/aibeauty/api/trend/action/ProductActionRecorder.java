package com.aibeauty.api.trend.action;

import java.sql.Timestamp;
import java.time.Clock;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 서비스 내 관심도 행동 기록 (FR-TRD-03). 트렌드 점수의 서비스 신호와 인기순 정렬이 읽는다.
 *
 * - 회원 ID 대신 계정과 분리된 actor_key로만 남긴다 (NFR-PRIV-04·05). 탈퇴하면 누구의 기록인지 알 수 없다.
 * - 같은 사람이 같은 상품에 같은 행동을 같은 날(Asia/Seoul) 여러 번 해도 1건만 남긴다.
 *   인기순은 기록 수를 그대로 세므로, 담기·빼기를 되풀이해 순위를 올리지 못하게 한다.
 * - 기록을 부른 기능의 트랜잭션 안에서 남긴다 (기능이 실패하면 기록도 남지 않는다).
 */
@Component
public class ProductActionRecorder {

	private final NamedParameterJdbcTemplate jdbc;
	private final Clock clock;

	public ProductActionRecorder(NamedParameterJdbcTemplate jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	/** 회원의 상품 행동을 남긴다. 탈퇴한 회원이면 아무것도 남기지 않는다 */
	public void record(long userId, long productId, ActionType type) {
		jdbc.update("""
				INSERT INTO product_actions (actor_key, product_id, action_type, occurred_at)
				SELECT u.actor_key, :productId, :type, :now
				FROM users u
				WHERE u.id = :userId
				  AND NOT EXISTS (SELECT 1 FROM product_actions pa
				                  WHERE pa.actor_key = u.actor_key AND pa.product_id = :productId AND pa.action_type = :type
				                    AND (pa.occurred_at AT TIME ZONE 'Asia/Seoul')::date
				                        = (CAST(:now AS timestamptz) AT TIME ZONE 'Asia/Seoul')::date)
				""", new MapSqlParameterSource().addValue("userId", userId)
			.addValue("productId", productId)
			.addValue("type", type.name())
			.addValue("now", Timestamp.from(clock.instant())));
	}

	/** DB CHECK 제약(ck_product_actions_type)과 같아야 한다 */
	public enum ActionType {
		VIEW, BOOKMARK, COMPARE, SHARE
	}
}
