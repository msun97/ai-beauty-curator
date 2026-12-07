"use client";

import { useEffect, useRef, useState } from "react";

import { describeError } from "@/lib/api/errors";
import type { TrendPage } from "@/lib/trend/types";

/**
 * 트렌드 순위 이어 불러오기 (useProductPages와 같은 방식).
 * - 첫 페이지는 서버에서 받아 시작하고, 첫 응답의 snapshotId로 같은 스냅샷의 다음 페이지를 이어 붙인다.
 * - sentinel이 화면에 들어오면 자동으로 다음 페이지를 부른다 (300px 앞에서 미리).
 * - 실패하면 자동 불러오기를 멈추고 오류 문구를 돌려준다 (화면은 "다시 시도" 버튼으로 loadMore를 부른다).
 * - onLoaded는 새로 붙인 항목으로 불린다 (궁합 배지 이어 불러오기).
 */
export function useTrendPages<T>(
  initial: TrendPage<T>,
  fetchPage: (page: number, snapshotId: number) => Promise<TrendPage<T>>,
  keyOf: (item: T) => number,
  onLoaded?: (added: T[]) => void,
) {
  const [items, setItems] = useState<T[]>(initial.items);
  const [page, setPage] = useState(initial.page);
  const [hasNext, setHasNext] = useState(initial.hasNext && initial.basis !== null);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const sentinel = useRef<HTMLDivElement>(null);

  async function loadMore() {
    if (loadingMore || !hasNext || !initial.basis) return;
    setLoadingMore(true);
    setLoadError(null);
    try {
      const next = await fetchPage(page + 1, initial.basis.snapshotId);
      const seen = new Set(items.map(keyOf));
      const added = next.items.filter((item) => !seen.has(keyOf(item)));
      setItems((prev) => [...prev, ...added]);
      setPage(next.page);
      setHasNext(next.hasNext);
      if (added.length > 0) onLoaded?.(added);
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
