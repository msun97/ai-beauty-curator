package com.aibeauty.api.review.api.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 상품 리뷰 세 줄 요약 (FR-REV-03, 04, 05). 요약이 없어도 200으로 주고 status로 까닭을 알린다.
 *
 * @param lines 요약 문장 (READY가 아니면 빈 목록)
 * @param scope 분석 범위 (READY가 아니면 null)
 */
public record ResReviewSummaryDTO(Status status, List<LineDTO> lines, ScopeDTO scope) {

	public ResReviewSummaryDTO {
		lines = List.copyOf(lines);
	}

	public enum Status {
		/** 현재 요약이 있다 (마지막 시도가 실패했어도 기존 요약을 보여준다) */
		READY,
		/** 근거 문장이 있는 분석 리뷰가 3건보다 적어 요약하지 않는다 */
		NOT_ENOUGH_REVIEWS,
		/** 요약할 만큼 분석했지만 아직 요약 전 */
		PENDING,
		/** 요약을 시도했지만 실패해 보여줄 요약이 없다 ("분석 불가") */
		UNAVAILABLE
	}

	/** @param evidences 이 문장의 근거가 된 원문 리뷰 문장 */
	public record LineDTO(int lineNo, String content, List<EvidenceDTO> evidences) {

		public LineDTO {
			evidences = List.copyOf(evidences);
		}
	}

	/**
	 * @param writtenAt 근거 리뷰 작성일 (없으면 null)
	 * @param sourceName 근거 리뷰 출처
	 */
	public record EvidenceDTO(long reviewId, String sentence, LocalDate writtenAt, String sourceName) {
	}

	/**
	 * @param reviewCount 요약에 쓴 리뷰 수
	 * @param periodStart 요약에 쓴 리뷰의 가장 이른 작성일 (작성일을 모두 모르면 null)
	 * @param periodEnd 요약에 쓴 리뷰의 가장 늦은 작성일 (작성일을 모두 모르면 null)
	 * @param analyzedAt 요약한 시각
	 */
	public record ScopeDTO(int reviewCount, LocalDate periodStart, LocalDate periodEnd, Instant analyzedAt) {
	}

	public static ResReviewSummaryDTO ready(List<LineDTO> lines, ScopeDTO scope) {
		return new ResReviewSummaryDTO(Status.READY, lines, scope);
	}

	/** 보여줄 요약이 없을 때 */
	public static ResReviewSummaryDTO empty(Status status) {
		if (status == Status.READY) {
			throw new IllegalArgumentException("READY에는 요약 문장이 있어야 합니다.");
		}
		return new ResReviewSummaryDTO(status, List.of(), null);
	}
}
