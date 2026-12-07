"use client";

import { useState } from "react";

import { BottomSheet } from "@/components/ui/BottomSheet";
import { Button } from "@/components/ui/Button";
import { TraceId } from "@/components/ui/TraceId";
import { ApiError, describeError, type ErrorDisplay } from "@/lib/api/errors";
import { cancelFeedback, fetchFeedbacks } from "@/lib/recommend/feedbackApi";
import type { FeedbackProduct } from "@/lib/recommend/types";
import { toast } from "@/lib/toast";

import { RecommendNow } from "./RecommendNow";

type Loaded = { items: FeedbackProduct[]; page: number; hasNext: boolean };

/**
 * "관심 없어요" 표시한 제품 관리 (FR-REC-04·06). 제외 안내의 버튼으로 연다.
 * 되돌린 제품은 다음 추천부터 다시 후보가 된다. 되돌린 게 있으면 닫기 대신 다시 추천받기를 권한다.
 */
export function NotInterestedSheet({ category }: { category: string | null }) {
  const [open, setOpen] = useState(false);
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<ErrorDisplay | null>(null);
  const [restored, setRestored] = useState<Set<number>>(() => new Set());
  const [restoring, setRestoring] = useState<number | null>(null);

  async function load(page: number) {
    setLoading(true);
    setError(null);
    try {
      const res = await fetchFeedbacks("NOT_INTERESTED", page);
      setLoaded((current) => ({
        items: page === 0 || !current ? res.items : [...current.items, ...res.items],
        page: res.page,
        hasNext: res.hasNext,
      }));
    } catch (e) {
      setError(describeError(e));
    } finally {
      setLoading(false);
    }
  }

  function show() {
    setOpen(true);
    setLoaded(null);
    setRestored(new Set());
    void load(0);
  }

  async function restore(productId: number) {
    setRestoring(productId);
    try {
      await cancelFeedback(productId);
      setRestored((current) => new Set(current).add(productId));
    } catch (e) {
      if (!(e instanceof ApiError) || e.status !== 401) toast.error(e);
    } finally {
      setRestoring(null);
    }
  }

  return (
    <>
      <button
        type="button"
        onClick={show}
        aria-haspopup="dialog"
        className="inline-flex min-h-11 items-center text-xs font-bold text-brand underline underline-offset-2 focus-visible:outline-2 focus-visible:outline-brand"
      >
        관심 없어요 표시한 제품 보기
      </button>
      <BottomSheet
        open={open}
        onClose={() => setOpen(false)}
        title="관심 없어요 표시한 제품"
        footer={
          restored.size > 0 ? (
            <RecommendNow category={category} mode="primary" onSuccess={() => setOpen(false)} />
          ) : (
            <Button variant="secondary" className="w-full" onClick={() => setOpen(false)}>
              닫기
            </Button>
          )
        }
      >
        <p className="text-sm text-muted">되돌린 제품은 다음 추천부터 다시 추천될 수 있어요.</p>
        {error ? (
          <div role="alert" className="mt-4 rounded-md bg-surface-muted px-4 py-4 text-center text-sm">
            <p className="text-ink">{error.message}</p>
            <TraceId value={error.traceId} className="mt-1" />
            <Button variant="secondary" className="mt-3" onClick={() => load(loaded?.page ?? 0)}>
              다시 시도
            </Button>
          </div>
        ) : !loaded ? (
          <p aria-busy="true" className="mt-6 text-center text-sm text-muted">
            불러오는 중…
          </p>
        ) : loaded.items.length === 0 ? (
          <p className="mt-6 text-center text-sm text-muted">관심 없어요 표시한 제품이 없어요.</p>
        ) : (
          <ul className="mt-4 flex flex-col divide-y divide-line">
            {loaded.items.map(({ product }) => {
              const done = restored.has(product.id);
              return (
                <li key={product.id} className="flex items-center gap-3 py-3">
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-xs text-muted">{product.brandName}</p>
                    <p className="line-clamp-2 text-sm font-bold break-keep text-ink">{product.name}</p>
                  </div>
                  {done ? (
                    <span role="status" className="shrink-0 text-sm text-muted">
                      되돌렸어요
                    </span>
                  ) : (
                    <Button
                      variant="secondary"
                      className="min-h-11 shrink-0 px-3 text-sm"
                      loading={restoring === product.id}
                      disabled={restoring !== null}
                      onClick={() => restore(product.id)}
                    >
                      되돌리기
                      <span className="sr-only">: {product.name}</span>
                    </Button>
                  )}
                </li>
              );
            })}
          </ul>
        )}
        {loaded?.hasNext && !error && (
          <Button variant="ghost" className="mt-2 w-full" loading={loading} onClick={() => load(loaded.page + 1)}>
            더 보기
          </Button>
        )}
      </BottomSheet>
    </>
  );
}
