"use client";

import { useCallback, useState, type FormEvent } from "react";

import { AdminCard, AdminPageHeader, Badge, EmptyState, TableSkeleton } from "@/components/admin/AdminUi";
import { usePagedList } from "@/components/admin/usePagedList";
import { Button } from "@/components/ui/Button";
import { Chip } from "@/components/ui/Chip";
import { FormAlert } from "@/components/ui/FormAlert";
import { Icon } from "@/components/ui/Icon";
import { adminApi } from "@/lib/admin/adminApi";
import type { AdminReview, ReviewAnalysisStatus } from "@/lib/admin/types";
import { toast } from "@/lib/toast";

const VISIBILITY_FILTERS = [
  { value: null, label: "전체" },
  { value: false, label: "보이는 리뷰" },
  { value: true, label: "숨긴 리뷰" },
] as const;

const ANALYSIS: Record<ReviewAnalysisStatus, string> = {
  PENDING: "분석 대기",
  DONE: "분석 완료",
  FAILED: "분석 실패",
  EXCLUDED: "분석 제외",
};

const SKIN: Record<string, string> = { DRY: "건성", OILY: "지성", COMBINATION: "복합성", NORMAL: "중성" };

/** 리뷰 목록과 숨김 (FR-ADM-05). 숨긴 리뷰는 서비스 리뷰 목록·AI 분석·요약 근거에서 빠진다 */
export function ReviewManager() {
  const [input, setInput] = useState("");
  const [query, setQuery] = useState("");
  const [hidden, setHidden] = useState<boolean | null>(null);
  const [changing, setChanging] = useState<number | null>(null);
  const fetchPage = useCallback((page: number) => adminApi.reviews({ query, hidden, page }), [query, hidden]);
  const { items, hasNext, error, loadingMore, loadMore, updateItems } = usePagedList<AdminReview>(fetchPage);

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setQuery(input.trim());
  }

  async function setReviewHidden(review: AdminReview, next: boolean) {
    setChanging(review.id);
    try {
      await adminApi.setReviewHidden(review.id, next);
      updateItems((prev) =>
        // 숨김 필터가 걸려 있으면 조건에서 벗어난 리뷰는 목록에서 뺀다
        hidden !== null && hidden !== next
          ? prev.filter((r) => r.id !== review.id)
          : prev.map((r) => (r.id === review.id ? { ...r, hidden: next } : r)),
      );
      toast.success(next ? "리뷰를 숨겼어요. 요약은 다음 분석 실행 때 다시 만들어요." : "리뷰를 다시 보이게 했어요.");
    } catch (e) {
      toast.error(e);
    } finally {
      setChanging(null);
    }
  }

  return (
    <div>
      <AdminPageHeader title="리뷰 관리" description="광고·욕설·개인정보가 담긴 리뷰를 숨겨요. 숨긴 리뷰는 언제든 다시 보이게 할 수 있어요." />
      <AdminCard>
        <div className="mb-4 flex flex-col gap-3">
          <form onSubmit={search} role="search" className="flex gap-2">
            <label htmlFor="review-search" className="sr-only">
              리뷰 검색
            </label>
            <input
              id="review-search"
              type="search"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder="리뷰 내용, 상품명 또는 브랜드"
              className="h-11 w-full max-w-sm rounded-md border border-line-strong bg-surface px-4 text-input text-ink placeholder:text-muted focus:border-brand focus:ring-2 focus:ring-brand/20 focus:outline-none"
            />
            <Button type="submit" variant="secondary" className="min-h-11">
              <Icon name="search" size={18} />
              검색
            </Button>
          </form>
          <div role="group" aria-label="숨김 여부" className="flex gap-2">
            {VISIBILITY_FILTERS.map((filter) => (
              <Chip
                key={filter.label}
                selected={hidden === filter.value}
                onClick={() => {
                  setHidden(filter.value);
                }}
              >
                {filter.label}
              </Chip>
            ))}
          </div>
        </div>
        {error && <FormAlert message={error.message} traceId={error.traceId} />}
        {items === null ? (
          <TableSkeleton label="리뷰를 불러오는 중" />
        ) : items.length === 0 ? (
          <EmptyState
            message={query || hidden !== null ? "조건에 맞는 리뷰가 없어요." : "아직 등록한 리뷰가 없어요. 오른쪽에서 리뷰 파일을 올려 주세요."}
            action={
              (query || hidden !== null) && (
                <Button
                  variant="secondary"
                  className="min-h-11"
                  onClick={() => {
                    setInput("");
                    setQuery("");
                    setHidden(null);
                  }}
                >
                  조건 지우기
                </Button>
              )
            }
          />
        ) : (
          <ul className="divide-y divide-line">
            {items.map((review) => (
              <li key={review.id} className={`flex gap-4 py-4 ${review.hidden ? "opacity-60" : ""}`}>
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-muted">
                    <span className="font-medium text-ink">
                      {review.brandName} {review.productName}
                    </span>
                    {review.rating !== null && <span className="tabular-nums">★ {review.rating}</span>}
                    {review.reviewerSkinType && <span>{SKIN[review.reviewerSkinType] ?? review.reviewerSkinType}</span>}
                    {review.writtenAt && <span className="tabular-nums">{review.writtenAt}</span>}
                    <span>{review.sourceName}</span>
                  </div>
                  <p className="mt-1.5 text-sm text-pretty whitespace-pre-line text-ink">{review.content}</p>
                  <div className="mt-2 flex flex-wrap gap-1.5">
                    {review.hidden && <Badge tone="danger">숨김</Badge>}
                    <Badge tone={review.analysisStatus === "FAILED" ? "danger" : "neutral"}>{ANALYSIS[review.analysisStatus]}</Badge>
                  </div>
                </div>
                <div className="shrink-0">
                  <Button
                    variant="secondary"
                    loading={changing === review.id}
                    onClick={() => setReviewHidden(review, !review.hidden)}
                    className="min-h-10 px-3 text-sm"
                  >
                    {review.hidden ? "다시 보이기" : "숨기기"}
                  </Button>
                </div>
              </li>
            ))}
          </ul>
        )}
        {hasNext && (
          <div className="mt-4 flex justify-center">
            <Button variant="secondary" loading={loadingMore} onClick={loadMore} className="min-h-11">
              더 보기
            </Button>
          </div>
        )}
      </AdminCard>
    </div>
  );
}
