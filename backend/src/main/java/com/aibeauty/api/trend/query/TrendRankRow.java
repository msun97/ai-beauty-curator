package com.aibeauty.api.trend.query;

import java.math.BigDecimal;

import com.aibeauty.api.trend.snapshot.TrendCalculator.RankChange;

/**
 * 스냅샷 항목 한 줄의 순위 정보.
 *
 * @param targetId 상품 ID 또는 성분 ID
 * @param searchGrowthRate 검색 증가율(%). 신호가 없으면 null
 * @param serviceGrowthRate 서비스 내 행동 증가율(%). 신호가 없으면 null
 */
public record TrendRankRow(long targetId, int rank, RankChange rankChange, Integer previousRank,
		BigDecimal searchGrowthRate, BigDecimal serviceGrowthRate) {
}
