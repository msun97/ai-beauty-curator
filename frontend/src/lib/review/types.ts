/** 상품 리뷰 세 줄 요약 (백엔드 ResReviewSummaryDTO, FR-REV-03·04·05) */

/**
 * - READY: 현재 요약이 있다 (마지막 시도가 실패했어도 기존 요약)
 * - NOT_ENOUGH_REVIEWS: 근거 문장이 있는 분석 리뷰가 3건보다 적어 요약하지 않는다
 * - PENDING: 요약할 만큼 분석했지만 아직 요약 전
 * - UNAVAILABLE: 요약을 시도했지만 실패해 보여줄 요약이 없다 ("분석 불가")
 */
export type ReviewSummaryStatus = "READY" | "NOT_ENOUGH_REVIEWS" | "PENDING" | "UNAVAILABLE";

/** 요약 문장의 근거가 된 원문 리뷰 문장 */
export type ReviewEvidence = {
  reviewId: number;
  sentence: string;
  /** 근거 리뷰 작성일 "2026-11-20" (모르면 null) */
  writtenAt: string | null;
  /** 근거 리뷰 출처 */
  sourceName: string;
};

export type ReviewSummaryLine = {
  lineNo: number;
  content: string;
  evidences: ReviewEvidence[];
};

/** 분석 범위 (FR-REV-04) */
export type ReviewSummaryScope = {
  /** 요약에 쓴 리뷰 수 */
  reviewCount: number;
  /** 요약에 쓴 리뷰의 가장 이른·늦은 작성일 (작성일을 모두 모르면 null) */
  periodStart: string | null;
  periodEnd: string | null;
  /** 요약한 시각 (ISO, UTC) */
  analyzedAt: string;
};

/** READY가 아니면 lines는 빈 목록, scope는 null */
export type ReviewSummary = {
  status: ReviewSummaryStatus;
  lines: ReviewSummaryLine[];
  scope: ReviewSummaryScope | null;
};
