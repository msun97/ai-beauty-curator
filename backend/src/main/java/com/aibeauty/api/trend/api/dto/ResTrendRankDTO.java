package com.aibeauty.api.trend.api.dto;

import java.math.BigDecimal;

import com.aibeauty.api.trend.query.TrendRankRow;

/**
 * 순위와 근거 (FR-TRD-02·04).
 *
 * @param rankChange 지난주 대비 UP · DOWN · SAME · NEW
 * @param previousRank 지난주 순위. NEW면 null
 * @param searchGrowthRate 검색량 증가율(%). 신호가 없으면 null
 * @param serviceGrowthRate 서비스 내 조회·저장·비교·공유 증가율(%). 신호가 없으면 null
 */
public record ResTrendRankDTO(int rank, String rankChange, Integer previousRank, BigDecimal searchGrowthRate,
		BigDecimal serviceGrowthRate) {

	public static ResTrendRankDTO from(TrendRankRow row) {
		return new ResTrendRankDTO(row.rank(), row.rankChange().name(), row.previousRank(), row.searchGrowthRate(),
				row.serviceGrowthRate());
	}
}
