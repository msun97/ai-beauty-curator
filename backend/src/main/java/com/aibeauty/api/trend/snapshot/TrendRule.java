package com.aibeauty.api.trend.snapshot;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 트렌드 산정 방식 (FR-TRD-03, docs/trend.md 2장). 스냅샷에 버전과 모든 값을 함께 저장해 같은 결과를 다시 계산할 수 있게 한다.
 *
 * @param methodVersion 산정 방식 버전 (trend_snapshots.method_version)
 * @param searchWeight 외부 관심도(검색 증가율) 비중
 * @param serviceWeight 서비스 내 관심도(행동 증가율) 비중
 * @param baseWeeks 대상 주와 비교할 직전 주 수
 * @param growthCap 신호 점수로 바꿀 때 증가율 상한(%). 이 이상은 100점
 * @param minSearchBase 직전 평균 보정값이 이보다 작으면 검색 신호를 쓰지 않는다 (작은 값의 증가가 부풀지 않게)
 * @param minServiceBase 직전 주 평균 행동 수가 이보다 작으면 서비스 신호를 쓰지 않는다
 * @param maxItems 저장할 최대 순위
 */
public record TrendRule(
		String methodVersion,
		int searchWeight,
		int serviceWeight,
		int baseWeeks,
		BigDecimal growthCap,
		BigDecimal minSearchBase,
		BigDecimal minServiceBase,
		int maxItems) {

	/** 산정 방식 v1.0: 검색 70 / 서비스 30, 최근 1주 대 직전 4주 평균, 상한 200%, 행동은 종류와 관계없이 1건 */
	public static final TrendRule V1 = new TrendRule("1.0", 70, 30, 4, new BigDecimal("200"), new BigDecimal("1"),
			new BigDecimal("5"), 100);

	/** trend_snapshots.weights에 저장할 값 (가중치와 기준값 전부) */
	public Map<String, Object> toWeights() {
		Map<String, Object> weights = new LinkedHashMap<>();
		weights.put("search", searchWeight);
		weights.put("service", serviceWeight);
		weights.put("baseWeeks", baseWeeks);
		weights.put("growthCap", growthCap);
		weights.put("minSearchBase", minSearchBase);
		weights.put("minServiceBase", minServiceBase);
		weights.put("actionWeight", "모든 행동 1건 (사용자·대상·종류·주마다 1회)");
		weights.put("maxItems", maxItems);
		return weights;
	}
}
