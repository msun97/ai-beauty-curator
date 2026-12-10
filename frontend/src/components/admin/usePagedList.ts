"use client";

import { useEffect, useState } from "react";

import type { Page } from "@/lib/admin/types";
import { describeError } from "@/lib/api/errors";

type State<T> = {
  /** 이 결과를 불러온 함수. 지금 함수와 다르면 새 조건으로 불러오는 중이다 */
  source: unknown;
  items: T[];
  page: number;
  hasNext: boolean;
  error: ReturnType<typeof describeError> | null;
};

/**
 * "더 보기" 목록. fetchPage가 바뀌면(검색 조건 변경) 첫 페이지부터 다시 불러온다.
 * fetchPage는 조건을 deps로 둔 useCallback으로 넘긴다.
 */
export function usePagedList<T>(fetchPage: (page: number) => Promise<Page<T>>) {
  const [state, setState] = useState<State<T>>({ source: null, items: [], page: 0, hasNext: false, error: null });
  const [loadingMore, setLoadingMore] = useState(false);

  useEffect(() => {
    let cancelled = false;
    fetchPage(0).then(
      (result) => {
        if (!cancelled) setState({ source: fetchPage, items: result.items, page: 0, hasNext: result.hasNext, error: null });
      },
      (e) => {
        if (!cancelled) setState({ source: fetchPage, items: [], page: 0, hasNext: false, error: describeError(e) });
      },
    );
    return () => {
      cancelled = true;
    };
  }, [fetchPage]);

  async function loadMore() {
    setLoadingMore(true);
    try {
      const result = await fetchPage(state.page + 1);
      setState((prev) => ({ ...prev, items: [...prev.items, ...result.items], page: prev.page + 1, hasNext: result.hasNext, error: null }));
    } catch (e) {
      setState((prev) => ({ ...prev, error: describeError(e) }));
    } finally {
      setLoadingMore(false);
    }
  }

  /** 불러온 목록을 고친다 (숨김 처리 등) */
  function updateItems(update: (items: T[]) => T[]) {
    setState((prev) => ({ ...prev, items: update(prev.items) }));
  }

  return {
    /** 새 조건으로 불러오는 중이면 null */
    items: state.source === fetchPage ? state.items : null,
    hasNext: state.source === fetchPage && state.hasNext,
    error: state.error,
    loadingMore,
    loadMore,
    updateItems,
  };
}
