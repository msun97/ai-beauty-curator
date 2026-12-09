import { formatCount } from "@/lib/format";
import { formatDate } from "@/lib/product/display";

import type { ReviewEvidence, ReviewSummaryScope, ReviewSummaryStatus } from "./types";

/**
 * 요약이 없을 때의 안내 (FR-REV-05). 분석 불가여도 상품 상세의 다른 정보는 그대로 보여준다.
 */
export const REVIEW_SUMMARY_NOTICE: Record<Exclude<ReviewSummaryStatus, "READY">, { title: string; body: string }> = {
  NOT_ENOUGH_REVIEWS: { title: "리뷰가 아직 적어요", body: "분석한 리뷰가 3건 이상 모이면 요약해 드려요." },
  PENDING: { title: "요약을 준비하고 있어요", body: "리뷰 분석이 끝나면 세 줄 요약을 보여드려요." },
  UNAVAILABLE: { title: "분석 불가", body: "리뷰를 요약하지 못했어요. 다음 분석 때 다시 시도해요." },
};

/** 조회 자체가 실패했을 때 (서버 오류·시간 초과) */
export const REVIEW_SUMMARY_LOAD_FAILED = { title: "요약을 불러오지 못했어요", body: "잠시 뒤 다시 확인해 주세요." };

const ANALYZED_AT = new Intl.DateTimeFormat("ko-KR", {
  timeZone: "Asia/Seoul",
  year: "numeric",
  month: "long",
  day: "numeric",
  hour: "numeric",
  minute: "2-digit",
});

/** 요약한 시각 → "2026년 12월 8일 오전 9:00" (한국 시간). 잘못된 값이면 null */
export function formatAnalyzedAt(value: string): string | null {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : ANALYZED_AT.format(date);
}

/** 리뷰 기간. 하루뿐이면 그 날짜 하나, 한쪽만 알면 아는 날짜만, 둘 다 모르면 null */
export function formatReviewPeriod(start: string | null, end: string | null): string | null {
  const from = formatDate(start);
  const to = formatDate(end);
  if (from && to) return from === to ? from : `${from} ~ ${to}`;
  return from ?? to;
}

/**
 * 분석 범위 (FR-REV-04): 사용한 리뷰 수, 리뷰 기간, 분석 시각.
 * 예: ["리뷰 1,240건", "2026. 06. 01. ~ 2026. 11. 30.", "2026년 12월 8일 오전 9:00 분석"]. 모르는 항목은 뺀다.
 */
export function reviewScopeParts(scope: ReviewSummaryScope): string[] {
  const period = formatReviewPeriod(scope.periodStart, scope.periodEnd);
  const analyzedAt = formatAnalyzedAt(scope.analyzedAt);
  return [`리뷰 ${formatCount(scope.reviewCount)}건`, period, analyzedAt && `${analyzedAt} 분석`].filter(
    (part): part is string => Boolean(part),
  );
}

/** 근거 리뷰의 출처와 작성일 ("올리브영 · 2026. 11. 20."). 작성일을 모르면 출처만 */
export function evidenceMeta(evidence: Pick<ReviewEvidence, "sourceName" | "writtenAt">): string {
  const writtenAt = formatDate(evidence.writtenAt);
  return writtenAt ? `${evidence.sourceName} · ${writtenAt}` : evidence.sourceName;
}
