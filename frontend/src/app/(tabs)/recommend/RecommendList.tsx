"use client";

import { useState } from "react";

import { compatCardParts } from "@/components/product/CompatBadge";
import { ProductCard } from "@/components/product/ProductCard";
import { Icon } from "@/components/ui/Icon";
import { ApiError } from "@/lib/api/errors";
import { nextFeedback } from "@/lib/recommend/display";
import { cancelFeedback, giveFeedback } from "@/lib/recommend/feedbackApi";
import type { FeedbackType, RecommendationItem } from "@/lib/recommend/types";
import { toast } from "@/lib/toast";

type RecommendListProps = {
  /** 피드백을 이 추천의 항목에 연결한다 */
  recommendationId: number;
  items: RecommendationItem[];
};

/**
 * 추천 상품 목록 (FR-REC-02·03·06). 순위 순서, 카드마다 궁합 배지와 핵심 이유 한 줄, 그 아래 피드백 버튼.
 * 상위 20개뿐이라 한 번에 그린다 (무한 스크롤 없음).
 *
 * 피드백은 누르자마자 화면에 반영하고, 저장에 실패하면 되돌린 뒤 토스트로 알린다.
 * "관심 없어요"는 다음 추천부터 빠진다 → 지금 카드는 흐리게 두고 되돌리기를 보여준다.
 */
export function RecommendList({ recommendationId, items }: RecommendListProps) {
  const [feedbacks, setFeedbacks] = useState<Record<number, FeedbackType | null>>(() =>
    Object.fromEntries(items.map((item) => [item.product.id, item.feedback])),
  );
  const [saving, setSaving] = useState<Set<number>>(() => new Set());

  async function change(productId: number, next: FeedbackType | null) {
    const previous = feedbacks[productId] ?? null;
    setFeedbacks((current) => ({ ...current, [productId]: next }));
    setSaving((current) => new Set(current).add(productId));
    try {
      if (next === null) await cancelFeedback(productId);
      else await giveFeedback(productId, next, recommendationId);
    } catch (e) {
      setFeedbacks((current) => ({ ...current, [productId]: previous }));
      // 로그인 만료는 공통 처리(로그인 화면으로)에 맡긴다
      if (!(e instanceof ApiError) || e.status !== 401) toast.error(e);
    } finally {
      setSaving((current) => {
        const rest = new Set(current);
        rest.delete(productId);
        return rest;
      });
    }
  }

  return (
    <ol aria-label="추천 제품" className="mt-4 flex flex-col gap-5 px-screen">
      {items.map((item) => {
        const productId = item.product.id;
        const feedback = feedbacks[productId] ?? null;
        const busy = saving.has(productId);
        const parts = compatCardParts({ productId, badge: item.badge, reason: item.reason });
        const dismissed = feedback === "NOT_INTERESTED";
        return (
          <li key={productId} className="flex flex-col gap-1.5">
            <p className="text-xs font-bold text-brand">{item.rank}위</p>
            <div className={dismissed ? "opacity-50" : undefined}>
              <ProductCard product={item.product} badge={parts.badge} note={parts.note} />
            </div>
            {dismissed ? (
              <p role="status" className="flex items-center justify-between gap-2 text-sm text-muted">
                다음 추천부터 빠져요.
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => change(productId, null)}
                  className="inline-flex min-h-11 items-center font-bold text-brand underline underline-offset-2 focus-visible:outline-2 focus-visible:outline-brand disabled:opacity-50"
                >
                  되돌리기
                  <span className="sr-only">: {item.product.name}</span>
                </button>
              </p>
            ) : (
              <div role="group" aria-label={`${item.product.name}에 대한 의견`} className="flex gap-2">
                <FeedbackButton
                  pressed={feedback === "INTERESTED"}
                  disabled={busy}
                  onClick={() => change(productId, nextFeedback(feedback, "INTERESTED"))}
                  icon="heart"
                >
                  관심 있어요
                </FeedbackButton>
                <FeedbackButton
                  pressed={false}
                  disabled={busy}
                  onClick={() => change(productId, nextFeedback(feedback, "NOT_INTERESTED"))}
                  icon="close"
                >
                  관심 없어요
                </FeedbackButton>
              </div>
            )}
          </li>
        );
      })}
    </ol>
  );
}

function FeedbackButton({
  pressed,
  disabled,
  onClick,
  icon,
  children,
}: {
  pressed: boolean;
  disabled: boolean;
  onClick: () => void;
  icon: "heart" | "close";
  children: string;
}) {
  return (
    <button
      type="button"
      aria-pressed={pressed}
      disabled={disabled}
      onClick={onClick}
      className={`inline-flex min-h-11 flex-1 items-center justify-center gap-1.5 rounded-md border text-sm transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:cursor-wait disabled:opacity-60 ${
        pressed
          ? "border-brand bg-brand-light font-bold text-brand-dark"
          : "border-line-strong bg-surface text-ink hover:bg-surface-muted"
      }`}
    >
      <Icon name={icon} size={15} />
      {children}
    </button>
  );
}
