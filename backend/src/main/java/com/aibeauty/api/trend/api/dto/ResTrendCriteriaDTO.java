package com.aibeauty.api.trend.api.dto;

import java.math.BigDecimal;

/**
 * 순위 산정 기준 (FR-TRD-04). 바텀시트에 그대로 보여준다.
 *
 * @param searchWeight 검색 증가율 비중
 * @param serviceWeight 서비스 내 행동 증가율 비중
 * @param baseWeeks 대상 주와 비교하는 직전 주 수
 * @param growthCap 이 증가율(%) 이상은 만점
 * @param minSearchBase 직전 평균 검색 보정값이 이보다 작으면 검색 신호를 쓰지 않는다
 * @param minServiceBase 직전 주 평균 행동 수가 이보다 작으면 서비스 신호를 쓰지 않는다
 * @param maxItems 최대 순위
 */
public record ResTrendCriteriaDTO(String methodVersion, int searchWeight, int serviceWeight, int baseWeeks,
		BigDecimal growthCap, BigDecimal minSearchBase, BigDecimal minServiceBase, int maxItems) {
}
