package com.aibeauty.api.trend.query;

import java.time.LocalDate;

import com.aibeauty.api.trend.snapshot.TrendTarget;

/**
 * 조회에 쓰는 스냅샷 한 개의 머리 정보.
 *
 * @param weights 저장된 가중치·기준값 JSON (trend_snapshots.weights)
 */
public record TrendSnapshotRef(long id, TrendTarget target, LocalDate periodStart, LocalDate periodEnd,
		String methodVersion, String weights) {
}
