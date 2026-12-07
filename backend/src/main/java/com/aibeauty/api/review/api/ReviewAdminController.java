package com.aibeauty.api.review.api;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.review.api.dto.ReqReviewImportDTO;
import com.aibeauty.api.review.api.dto.ResReviewAnalysisRetryDTO;
import com.aibeauty.api.review.api.dto.ResReviewAnalysisStatusDTO;
import com.aibeauty.api.review.api.dto.ResReviewImportDTO;
import com.aibeauty.api.review.application.ReviewAnalysisRunner;
import com.aibeauty.api.review.application.ReviewImportService;
import com.aibeauty.api.review.domain.ReviewErrorCode;

import jakarta.validation.Valid;

/**
 * 리뷰 데이터 등록 (FR-ADM-05)과 AI 분석 관리 (FR-ADM-07). 관리자만 쓸 수 있다 (SecurityConfig: /api/admin/** → ADMIN).
 * 파일 형식은 ReviewFileParser 설명을 따른다. 행 오류가 있으면 200 + saved=false와 행별 오류를 돌려준다.
 * 분석 실행 요청은 AI 응답을 기다리지 않고 202로 바로 답한다. 이미 실행 중이면 409.
 */
@RestController
@RequestMapping("/api/admin/reviews")
public class ReviewAdminController {

	private final ReviewImportService reviewImportService;
	private final ReviewAnalysisRunner analysisRunner;

	public ReviewAdminController(ReviewImportService reviewImportService, ReviewAnalysisRunner analysisRunner) {
		this.reviewImportService = reviewImportService;
		this.analysisRunner = analysisRunner;
	}

	/** multipart/form-data: file(TSV) + 출처 정보(sourceName 등). dryRun=true면 검사만 한다 */
	@PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ResReviewImportDTO importFile(@RequestPart("file") MultipartFile file,
			@Valid @ModelAttribute ReqReviewImportDTO request) {
		return ResReviewImportDTO
			.from(reviewImportService.importFile(readUtf8(file), request.toSource(), request.dryRunOrFalse()));
	}

	/** 대기 리뷰 분석과 요약을 지금 실행한다 */
	@PostMapping("/analysis/run")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public void runAnalysis() {
		analysisRunner.start();
	}

	/** 분석에 실패한 리뷰를 모두 대기로 돌리고 실행한다. 마지막 요약 시도가 실패한 상품도 요약을 다시 시도한다 */
	@PostMapping("/analysis/retry-failed")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public ResReviewAnalysisRetryDTO retryFailed() {
		return ResReviewAnalysisRetryDTO.of(analysisRunner.retryFailed());
	}

	/** 실행 중인지, 분석 상태별 리뷰 수, 마지막 실행 결과 */
	@GetMapping("/analysis/status")
	public ResReviewAnalysisStatusDTO analysisStatus() {
		return ResReviewAnalysisStatusDTO.of(analysisRunner.isRunning(), analysisRunner.reviewCounts(),
				analysisRunner.lastRun().orElse(null));
	}

	/** UTF-8이 아니면(엑셀 기본 저장 등) 글자가 깨진 채 저장되지 않게 거절한다 */
	private static String readUtf8(MultipartFile file) {
		if (file.isEmpty()) {
			throw new BusinessException(ReviewErrorCode.INVALID_REVIEW_FILE);
		}
		try {
			return StandardCharsets.UTF_8.newDecoder()
				.onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT)
				.decode(ByteBuffer.wrap(file.getBytes()))
				.toString();
		}
		catch (CharacterCodingException e) {
			throw new BusinessException(ReviewErrorCode.INVALID_REVIEW_FILE);
		}
		catch (IOException e) {
			throw new IllegalStateException("업로드한 파일을 읽지 못했습니다.", e);
		}
	}
}
