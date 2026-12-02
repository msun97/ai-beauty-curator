package com.aibeauty.api.review.api.dto;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

import com.aibeauty.api.review.application.ReviewImportService.Source;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

/**
 * 리뷰 파일 일괄 등록의 출처 정보 (FR-ADM-05, NFR-LEG-02). 파일은 multipart의 file 파트로 따로 받는다.
 *
 * @param usageTerms 이용 조건. 새 출처면 필수, 기존 출처는 비우면 기존 값 유지
 * @param dryRun true면 검사 결과만 돌려주고 저장하지 않는다
 */
public record ReqReviewImportDTO(
		@NotBlank(message = "출처 이름을 적어 주세요.")
		@Size(max = 100, message = "출처 이름은 100자 이하로 적어 주세요.")
		String sourceName,

		@Size(max = 500, message = "출처 주소는 500자 이하로 적어 주세요.")
		String sourceUrl,

		@Size(max = 2000, message = "이용 조건은 2000자 이하로 적어 주세요.")
		String usageTerms,

		@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
		@PastOrPresent(message = "수집일이 미래예요.")
		LocalDate collectedAt,

		Boolean dryRun) {

	public Source toSource() {
		return new Source(sourceName.strip(), sourceUrl, usageTerms, collectedAt);
	}

	public boolean dryRunOrFalse() {
		return Boolean.TRUE.equals(dryRun);
	}
}
