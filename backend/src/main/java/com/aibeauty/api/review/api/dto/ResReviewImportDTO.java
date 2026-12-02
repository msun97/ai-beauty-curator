package com.aibeauty.api.review.api.dto;

import java.util.List;

import com.aibeauty.api.review.application.ReviewImportService.Report;

/**
 * 리뷰 파일 일괄 등록 결과. 행 오류가 있으면 saved=false이고 아무것도 저장되지 않았다.
 *
 * @param errors 줄 번호 순, 최대 100개 (errorCount가 전체 개수). 줄 번호 0은 파일 전체·출처 오류
 */
public record ResReviewImportDTO(boolean saved, boolean dryRun, int totalRows, int newReviews, int duplicates,
		Long sourceId, int errorCount, List<LineErrorDTO> errors) {

	public record LineErrorDTO(int lineNo, String column, String message) {
	}

	public static ResReviewImportDTO from(Report report) {
		return new ResReviewImportDTO(report.saved(), report.dryRun(), report.totalRows(), report.newReviews(),
				report.duplicates(), report.sourceId(), report.errorCount(),
				report.errors().stream().map(e -> new LineErrorDTO(e.lineNo(), e.column(), e.message())).toList());
	}
}
