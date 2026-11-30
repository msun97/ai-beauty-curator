"use client";

import { useEffect, useRef, useState } from "react";

import { describeError } from "@/lib/api/errors";
import type { Page, ProductCard } from "@/lib/search/types";

/**
 * 제품 목록 이어 불러오기 (검색 제품 탭, 성분별 제품 목록 공용).
 * - 첫 페이지는 서버에서 받아 시작하고, fetchPage(다음 페이지 번호)로 이어 붙인다. 이미 있는 상품은 빼고 붙인다.
 * - sentinel을 목록 끝에 두면 화면에 들어올 때 자동으로 다음 페이지를 부른다 (300px 앞에서 미리).
 * - 실패하면 자동 불러오기를 멈추고 오류 문구를 돌려준다 (화면은 "다시 시도" 버튼으로 loadMore를 부른다).
 * 조건(검색어·정렬 등)이 바뀌면 부모가 key를 바꿔 처음부터 다시 시작한다.
 */
export function useProductPages(initial: Page<ProductCard>, fetchPage: (page: number) => Promise<Page<ProductCard>>) {
  const [items, setItems] = useState<ProductCard[]>(initial.items);
  const [page, setPage] = useState(initial.page);
  const [hasNext, setHasNext] = useState(initial.hasNext);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const sentinel = useRef<HTMLDivElement>(null);

  async function loadMore() {
    if (loadingMore || !hasNext) return;
    setLoadingMore(true);
    setLoadError(null);
    try {
      const next = await fetchPage(page + 1);
      setItems((prev) => {
        const seen = new Set(prev.map((p) => p.id));
        return [...prev, ...next.items.filter((p) => !seen.has(p.id))];
      });
      setPage(next.page);
      setHasNext(next.hasNext);
    } catch (e) {
      setLoadError(describeError(e).message);
    } finally {
      setLoadingMore(false);
    }
  }

  // 관찰자는 hasNext·오류가 바뀔 때만 다시 만들고, 항상 최신 loadMore를 부른다
  const loadMoreRef = useRef(loadMore);
  useEffect(() => {
    loadMoreRef.current = loadMore;
  });
  useEffect(() => {
    const target = sentinel.current;
    if (!target || !hasNext || loadError) return;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) void loadMoreRef.current();
      },
      { rootMargin: "300px" },
    );
    observer.observe(target);
    return () => observer.disconnect();
  }, [hasNext, loadError]);

  return { items, hasNext, loadingMore, loadError, loadMore, sentinel };
}
