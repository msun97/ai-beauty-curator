package com.aibeauty.api.trend.action;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.trend.action.ProductActionRecorder.ActionType;

/**
 * 상품 공유 기록 (FR-SHR-02, FR-TRD-03). 공유 자체(링크 복사·메신저 보내기)는 화면에서 하고, 서버는 행동만 남긴다.
 * 비회원 공유는 계정의 actor_key가 없어 남기지 않는다 (화면은 비회원이면 부르지 않는다).
 */
@Service
public class ProductShareService {

	private final NamedParameterJdbcTemplate jdbc;
	private final ProductActionRecorder actionRecorder;

	public ProductShareService(NamedParameterJdbcTemplate jdbc, ProductActionRecorder actionRecorder) {
		this.jdbc = jdbc;
		this.actionRecorder = actionRecorder;
	}

	/** 없거나 숨긴 상품이면 NOT_FOUND */
	@Transactional
	public void recordShare(long userId, long productId) {
		Integer active = jdbc.queryForObject("SELECT count(*) FROM products WHERE id = :productId AND status = 'ACTIVE'",
				new MapSqlParameterSource("productId", productId), Integer.class);
		if (active == null || active == 0) {
			throw new BusinessException(CommonErrorCode.NOT_FOUND, "productId=" + productId);
		}
		actionRecorder.record(userId, productId, ActionType.SHARE);
	}
}
