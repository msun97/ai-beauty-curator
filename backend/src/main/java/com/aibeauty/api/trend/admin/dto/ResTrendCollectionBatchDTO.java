package com.aibeauty.api.trend.admin.dto;

import java.time.Instant;
import java.time.LocalDate;

import com.aibeauty.api.trend.admin.TrendKeywordAdminService.Batch;

/** 트렌드 수집 실행 한 번. status: RUNNING, SUCCESS, PARTIAL, FAILED */
public record ResTrendCollectionBatchDTO(long id, LocalDate periodStart, LocalDate periodEnd, String status,
		int requestCount, String errorMessage, Instant startedAt, Instant finishedAt) {

	public static ResTrendCollectionBatchDTO from(Batch batch) {
		return new ResTrendCollectionBatchDTO(batch.id(), batch.periodStart(), batch.periodEnd(), batch.status(),
				batch.requestCount(), batch.errorMessage(), batch.startedAt(), batch.finishedAt());
	}
}
