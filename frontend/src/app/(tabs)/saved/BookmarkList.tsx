"use client";

import { useState } from "react";

import { compatCardParts } from "@/components/product/CompatBadge";
import { CompatNotice } from "@/components/product/CompatNotice";
import { ProductCard } from "@/components/product/ProductCard";
import { useCompatBadges } from "@/components/product/useCompatBadges";
import { useProductPages } from "@/components/product/useProductPages";
import { Button } from "@/components/ui/Button";
import { Icon } from "@/components/ui/Icon";
import { bookmarkApi } from "@/lib/bookmark/bookmarkApi";
import { savedOnLabel } from "@/lib/bookmark/display";
import type { BookmarkedProduct } from "@/lib/bookmark/types";
import { SAVED_PATH } from "@/lib/bookmark/paths";
import type { BadgeState } from "@/lib/compat/badgeState";
import type { Page } from "@/lib/search/types";
import { toast } from "@/lib/toast";

import { EmptySaved } from "./EmptySaved";

type BookmarkListProps = {
  initial: Page<BookmarkedProduct>;
  /** 첫 페이지 궁합 배지 (서버에서 받음) */
  badgeState: BadgeState;
};

/**
 * 북마크 목록 (FR-SHR-01). 최근 저장순, 아래로 내리면 다음 페이지를 이어 불러온다.
 * 카드마다 저장한 날과 궁합 배지를 붙이고, 해제하면 그 자리에 "되돌리기"를 남긴다 (다시 추가해도 저장 시각은 새로 정해진다).
 */
export function BookmarkList({ initial, badgeState }: BookmarkListProps) {
  // 카드는 상품 정보만 쓰므로 저장 시각은 따로 모아 둔다
  const [savedAt, setSavedAt] = useState<Record<number, string>>(() =>
    Object.fromEntries(initial.items.map((i) => [i.product.id, i.createdAt])),
  );
  const { items, hasNext, loadingMore, loadError, loadMore, sentinel } = useProductPages(
    { ...initial, items: initial.items.map((i) => i.product) },
    async (page) => {
      const next = await bookmarkApi.page(page);
      setSavedAt((prev) => ({ ...prev, ...Object.fromEntries(next.items.map((i) => [i.product.id, i.createdAt])) }));
      return { ...next, items: next.items.map((i) => i.product) };
    },
  );
  const badges = useCompatBadges(
    badgeState,
    initial.items.map((i) => i.product.id),
    items.map((p) => p.id),
  );
  const [removed, setRemoved] = useState<ReadonlySet<number>>(new Set());
  const [busy, setBusy] = useState<number | null>(null);

  async function toggle(productId: number, remove: boolean) {
    if (busy !== null) return;
    setBusy(productId);
    try {
      if (remove) await bookmarkApi.remove(productId);
      else await bookmarkApi.add(productId);
      setRemoved((prev) => {
        const next = new Set(prev);
        if (remove) next.add(productId);
        else next.delete(productId);
        return next;
      });
    } catch (e) {
      toast.error(e);
    } finally {
      setBusy(null);
    }
  }

  if (items.length === 0) return <EmptySaved />;

  return (
    <section aria-labelledby="bookmark-list" className="mt-6">
      <h2 id="bookmark-list" className="text-lg font-bold">
        저장한 제품
      </h2>
      {badgeState.kind !== "ready" && badgeState.kind !== "unavailable" && (
        <CompatNotice gate={badgeState.kind} returnTo={SAVED_PATH} className="mt-3" />
      )}
      <ul className="mt-3 flex flex-col gap-3">
        {items.map((product) =>
          removed.has(product.id) ? (
            <li
              key={product.id}
              className="flex min-h-14 items-center justify-between gap-3 rounded-card bg-surface-muted px-4 text-sm"
            >
              <span className="min-w-0 truncate text-muted">
                <span className="text-ink">{product.name}</span> 저장을 해제했어요
              </span>
              <button
                type="button"
                onClick={() => toggle(product.id, false)}
                disabled={busy === product.id}
                className="min-h-11 shrink-0 font-bold text-brand underline underline-offset-2 focus-visible:outline-2 focus-visible:outline-brand disabled:opacity-50"
              >
                되돌리기
              </button>
            </li>
          ) : (
            <li key={product.id} className="relative">
              <ProductCard
                product={product}
                badge={compatCardParts(badges[product.id]).badge}
                note={
                  <>
                    {compatCardParts(badges[product.id]).note}
                    <p className="pr-10 text-xs text-muted">{savedOnLabel(savedAt[product.id])}</p>
                  </>
                }
              />
              <button
                type="button"
                onClick={() => toggle(product.id, true)}
                disabled={busy === product.id}
                aria-label={`${product.name} 저장 해제`}
                className="absolute right-1 bottom-1 flex size-11 items-center justify-center rounded-full text-brand hover:bg-surface-muted focus-visible:outline-2 focus-visible:outline-brand disabled:opacity-50"
              >
                <Icon name="bookmark" size={20} className="fill-current" />
              </button>
            </li>
          ),
        )}
      </ul>
      <div ref={sentinel} className="mt-4 flex flex-col items-center gap-2">
        {loadError && (
          <p role="alert" className="text-sm text-danger">
            {loadError}
          </p>
        )}
        {hasNext && (
          <Button variant="secondary" loading={loadingMore} onClick={loadMore} className="w-full">
            {loadError ? "다시 시도" : "더 보기"}
          </Button>
        )}
      </div>
    </section>
  );
}
