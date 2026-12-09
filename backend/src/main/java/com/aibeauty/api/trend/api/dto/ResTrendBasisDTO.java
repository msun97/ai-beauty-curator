package com.aibeauty.api.trend.api.dto;

import java.time.LocalDate;

/**
 * 순위의 기준이 된 스냅샷.
 *
 * @param snapshotId 다음 페이지를 같은 스냅샷에서 받으려면 이 값을 넘긴다
 * @param periodStart 대상 주 월요일
 * @param periodEnd 대상 주 일요일
 * @param delayed 지난주 스냅샷이 아직 없어 직전 스냅샷을 보여주는 중 (NFR-REL-03)
 */
public record ResTrendBasisDTO(long snapshotId, LocalDate periodStart, LocalDate periodEnd, String methodVersion,
		boolean delayed) {
}
