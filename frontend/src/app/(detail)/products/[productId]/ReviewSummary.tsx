import { unstable_rethrow } from "next/navigation";
import type { ReactNode } from "react";

import { Icon } from "@/components/ui/Icon";
import {
  evidenceMeta,
  REVIEW_SUMMARY_LOAD_FAILED,
  REVIEW_SUMMARY_NOTICE,
  reviewScopeParts,
} from "@/lib/review/display";
import { getReviewSummary } from "@/lib/review/getReviewSummary";
import type { ReviewSummary as ReviewSummaryData, ReviewSummaryLine } from "@/lib/review/types";

/**
 * 상품 상세의 리뷰 AI 요약 (FR-REV-03·04·05).
 * - 세 줄 요약, 줄마다 "근거 보기"로 근거가 된 원문 리뷰 문장과 출처·작성일을 펼친다
 * - 아래에 분석 범위(리뷰 수·기간·분석 시각)를 적는다
 * - 요약이 없으면(리뷰 부족·요약 전·분석 불가) 같은 자리에 까닭을 알린다
 * - 불러오지 못해도 이 자리만 안내로 바꾸고 상품 상세의 다른 정보는 그대로 보여준다
 */
export async function ReviewSummary({ productId }: { productId: number }) {
  let summary: ReviewSummaryData | null;
  try {
    summary = await getReviewSummary(productId);
  } catch (e) {
    unstable_rethrow(e);
    return (
      <ReviewSummaryFrame>
        <SummaryNotice {...REVIEW_SUMMARY_LOAD_FAILED} />
      </ReviewSummaryFrame>
    );
  }
  // 상품은 있는데 요약 조회만 404 (그 사이 숨김 처리 등) → 자리를 비운다
  if (!summary) return null;

  if (summary.status !== "READY" || !summary.scope || summary.lines.length === 0) {
    const notice = summary.status === "READY" ? REVIEW_SUMMARY_NOTICE.UNAVAILABLE : REVIEW_SUMMARY_NOTICE[summary.status];
    return (
      <ReviewSummaryFrame>
        <SummaryNotice {...notice} />
      </ReviewSummaryFrame>
    );
  }

  return (
    <ReviewSummaryFrame>
      <ul className="mt-3 flex flex-col gap-2">
        {summary.lines.map((line) => (
          <SummaryLine key={line.lineNo} line={line} />
        ))}
      </ul>
      <p className="mt-3 text-xs text-muted">{reviewScopeParts(summary.scope).join(" · ")}</p>
      <p className="mt-1 text-xs text-muted">AI가 리뷰를 요약한 내용이라 실제 사용감과 다를 수 있어요.</p>
    </ReviewSummaryFrame>
  );
}

/** 제목과 AI 표시. 요약이 없을 때도 같은 자리를 쓴다 */
function ReviewSummaryFrame({ children }: { children: ReactNode }) {
  return (
    <section aria-labelledby="review-summary" className="mt-8">
      <div className="flex items-center gap-2">
        <h2 id="review-summary" className="text-lg font-bold">
          리뷰 AI 요약
        </h2>
        <span className="inline-flex items-center gap-0.5 rounded-sm bg-brand-light px-1.5 py-0.5 text-xs font-bold text-brand-dark">
          <Icon name="sparkle" size={13} />
          AI
        </span>
      </div>
      {children}
    </section>
  );
}

/**
 * 요약 한 줄. 근거가 있으면 눌러서 원문 리뷰 문장을 펼친다
 * (details/summary라 스크립트 없이 열리고 키보드·스크린리더도 기본으로 지원한다).
 */
function SummaryLine({ line }: { line: ReviewSummaryLine }) {
  const content = (
    <span className="flex min-w-0 flex-1 gap-2">
      <span aria-hidden="true" className="mt-2 size-1.5 shrink-0 rounded-full bg-brand" />
      <span className="min-w-0 text-sm break-keep text-ink">{line.content}</span>
    </span>
  );

  if (line.evidences.length === 0) {
    return <li className="rounded-md bg-surface-muted px-4 py-3">{content}</li>;
  }

  return (
    <li className="rounded-md bg-surface-muted">
      <details className="group">
        <summary className="flex cursor-pointer list-none items-start gap-2 rounded-md px-4 py-3 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand [&::-webkit-details-marker]:hidden">
          {content}
          <span className="inline-flex shrink-0 items-center gap-0.5 pt-0.5 text-xs font-bold text-brand-dark">
            근거 보기
            <Icon
              name="chevronDown"
              size={12}
              className="transition-transform group-open:rotate-180 motion-reduce:transition-none"
            />
          </span>
        </summary>
        <div className="mx-4 mb-3 border-t border-line pt-3">
          <p className="text-xs font-bold text-muted">관련 원문 리뷰 {line.evidences.length}건</p>
          <ul className="mt-2 flex flex-col gap-2.5">
            {line.evidences.map((evidence) => (
              <li key={`${evidence.reviewId}-${evidence.sentence}`}>
                <blockquote className="text-sm break-keep text-ink">“{evidence.sentence}”</blockquote>
                <p className="mt-0.5 text-xs text-muted">{evidenceMeta(evidence)}</p>
              </li>
            ))}
          </ul>
        </div>
      </details>
    </li>
  );
}

/** 요약이 없거나 불러오지 못했을 때의 안내 */
function SummaryNotice({ title, body }: { title: string; body: string }) {
  return (
    <div className="mt-3 flex gap-3 rounded-md bg-surface-muted px-4 py-4">
      <Icon name="info" size={18} className="mt-0.5 shrink-0 text-subtle" />
      <div>
        <p className="text-sm font-bold text-ink">{title}</p>
        <p className="mt-0.5 text-sm break-keep text-muted">{body}</p>
      </div>
    </div>
  );
}
