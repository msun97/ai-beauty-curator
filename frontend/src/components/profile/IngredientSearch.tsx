"use client";

import { useEffect, useId, useRef, useState } from "react";

import { Icon } from "@/components/ui/Icon";
import { SEARCH_QUERY_MAX_LENGTH } from "@/lib/search/params";
import { searchApi } from "@/lib/search/searchApi";
import type { Autocomplete } from "@/lib/search/types";

const DEBOUNCE_MS = 200;

export type IngredientResult = Autocomplete["ingredients"][number];

/**
 * 검색 결과 행의 상태.
 * - available: 누르면 추가
 * - added: 이미 이 목록에 있음 (누를 수 없음)
 * - other: 반대쪽 목록에 있음 (label로 알리고, 누르면 옮기기 등 화면이 정한 동작)
 * - busy: 처리 중
 * - blocked: 개수 제한 등으로 추가할 수 없음
 */
export type ResultStatus =
  | { kind: "available" }
  | { kind: "added" }
  | { kind: "other"; label: string }
  | { kind: "busy" }
  | { kind: "blocked" };

type SearchState =
  | { status: "idle" }
  | { status: "loading" }
  | { status: "done"; results: IngredientResult[] }
  | { status: "error" };

type IngredientSearchProps = {
  statusOf: (ingredientId: number) => ResultStatus;
  /** 결과를 눌렀을 때. true를 돌려주면 검색어를 비운다 */
  onSelect: (result: IngredientResult) => boolean | Promise<boolean>;
  placeholder?: string;
};

/**
 * 성분 검색 (FR-PRF-02, 03). 성분명이나 별칭으로 찾으면 표준 성분이 나온다.
 * 입력을 멈추고 0.2초 뒤 자동완성 API를 부르고, 새 입력이 오면 이전 요청은 취소한다.
 * 온보딩(기피 성분 단계)과 선호·기피 성분 관리 화면이 같이 쓴다.
 */
export function IngredientSearch({
  statusOf,
  onSelect,
  placeholder = "성분명을 검색해 보세요 (예: 에탄올)",
}: IngredientSearchProps) {
  const [query, setQuery] = useState("");
  const [search, setSearch] = useState<SearchState>({ status: "idle" });
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const request = useRef<AbortController | null>(null);
  const inputId = useId();

  useEffect(
    () => () => {
      if (timer.current) clearTimeout(timer.current);
      request.current?.abort();
    },
    [],
  );

  function onQueryChange(value: string) {
    setQuery(value);
    if (timer.current) clearTimeout(timer.current);
    request.current?.abort();
    const q = value.trim();
    if (!q) {
      setSearch({ status: "idle" });
      return;
    }
    setSearch({ status: "loading" });
    timer.current = setTimeout(async () => {
      const controller = new AbortController();
      request.current = controller;
      try {
        const data = await searchApi.autocomplete(q, controller.signal);
        if (!controller.signal.aborted) setSearch({ status: "done", results: data.ingredients });
      } catch {
        if (!controller.signal.aborted) setSearch({ status: "error" });
      }
    }, DEBOUNCE_MS);
  }

  async function select(result: IngredientResult) {
    if (await onSelect(result)) onQueryChange("");
  }

  return (
    <div>
      <label htmlFor={inputId} className="sr-only">
        성분 검색
      </label>
      <div className="flex h-12 items-center gap-2 rounded-md bg-surface-muted pr-1 pl-4 focus-within:outline-2 focus-within:outline-brand">
        <Icon name="search" size={20} className="shrink-0 text-subtle" />
        <input
          id={inputId}
          type="search"
          enterKeyHint="search"
          autoComplete="off"
          maxLength={SEARCH_QUERY_MAX_LENGTH}
          placeholder={placeholder}
          value={query}
          onChange={(e) => onQueryChange(e.target.value)}
          className="h-full min-w-0 flex-1 bg-transparent text-input text-ink outline-none placeholder:text-muted [&::-webkit-search-cancel-button]:hidden"
        />
        {query && (
          <button
            type="button"
            aria-label="검색어 지우기"
            onClick={() => onQueryChange("")}
            className="flex size-11 shrink-0 items-center justify-center rounded-md text-subtle hover:text-ink focus-visible:outline-2 focus-visible:outline-brand"
          >
            <Icon name="close" size={18} />
          </button>
        )}
      </div>
      <SearchResults search={search} statusOf={statusOf} onSelect={select} />
    </div>
  );
}

const ACTION_LABEL: Record<Exclude<ResultStatus["kind"], "other">, string> = {
  available: "추가",
  added: "추가됨",
  busy: "처리 중",
  blocked: "추가",
};

function SearchResults({
  search,
  statusOf,
  onSelect,
}: {
  search: SearchState;
  statusOf: (ingredientId: number) => ResultStatus;
  onSelect: (result: IngredientResult) => void;
}) {
  if (search.status === "idle") return null;
  if (search.status === "loading") {
    return <p className="mt-3 px-1 text-sm text-subtle">찾는 중…</p>;
  }
  if (search.status === "error") {
    return <p className="mt-3 px-1 text-sm text-danger">성분을 찾지 못했어요. 잠시 후 다시 시도해 주세요.</p>;
  }
  if (search.results.length === 0) {
    return <p className="mt-3 px-1 text-sm text-subtle">일치하는 성분이 없어요. 다른 이름으로 검색해 보세요.</p>;
  }
  return (
    <ul aria-label="성분 검색 결과" className="mt-2 divide-y divide-line rounded-md border border-line">
      {search.results.map((result) => {
        const status = statusOf(result.id);
        const disabled = status.kind === "added" || status.kind === "busy" || status.kind === "blocked";
        const label = status.kind === "other" ? status.label : ACTION_LABEL[status.kind];
        return (
          <li key={result.id}>
            <button
              type="button"
              disabled={disabled}
              aria-busy={status.kind === "busy" || undefined}
              onClick={() => onSelect(result)}
              className="flex min-h-12 w-full items-center justify-between gap-3 px-4 py-2 text-left hover:bg-surface-muted focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brand disabled:cursor-default disabled:hover:bg-transparent"
            >
              <span className="min-w-0">
                <span className="block truncate text-base">{result.standardName}</span>
                {result.matchedAlias && (
                  <span className="block truncate text-xs text-muted">
                    &apos;{result.matchedAlias}&apos;(으)로 찾은 성분
                  </span>
                )}
              </span>
              <span
                className={`shrink-0 text-sm font-bold ${
                  disabled ? "text-subtle" : status.kind === "other" ? "text-muted" : "text-brand"
                }`}
              >
                {label}
              </span>
            </button>
          </li>
        );
      })}
    </ul>
  );
}
