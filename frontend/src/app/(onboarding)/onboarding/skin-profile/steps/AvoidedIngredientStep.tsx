import { useEffect, useId, useRef, useState } from "react";

import { Icon } from "@/components/ui/Icon";
import { addAvoided } from "@/lib/profile/onboardingDraft";
import { SEARCH_QUERY_MAX_LENGTH } from "@/lib/search/params";
import { searchApi } from "@/lib/search/searchApi";
import type { Autocomplete } from "@/lib/search/types";

import type { StepProps } from "../OnboardingFlow";
import { StepHeading } from "./StepHeading";

const DEBOUNCE_MS = 200;

type Result = Autocomplete["ingredients"][number];
type SearchState = { status: "idle" } | { status: "loading" } | { status: "done"; results: Result[] } | { status: "error" };

/**
 * 3단계: 기피 성분 (FR-PRF-02, 최대 20개, 건너뛸 수 있음).
 * 성분명이나 별칭으로 검색해 추가하면 표준 성분으로 담긴다. 실제 등록은 프로필을 저장할 때 한다.
 */
export function AvoidedIngredientStep({ draft, updateDraft, options }: StepProps) {
  const max = options.limits.maxAvoidedIngredients;
  const [query, setQuery] = useState("");
  const [search, setSearch] = useState<SearchState>({ status: "idle" });
  /** 스크린 리더에 알릴 추가·빼기 결과 */
  const [announcement, setAnnouncement] = useState("");
  const [limitError, setLimitError] = useState(false);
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

  function add(result: Result) {
    const { list, result: outcome } = addAvoided(draft.avoided, { id: result.id, name: result.standardName }, max);
    setLimitError(outcome === "limit");
    if (outcome === "limit") return;
    updateDraft((d) => ({ ...d, avoided: list }));
    if (outcome === "added") setAnnouncement(`${result.standardName}을(를) 추가했어요.`);
    setQuery("");
    setSearch({ status: "idle" });
  }

  function remove(id: number, name: string) {
    updateDraft((d) => ({ ...d, avoided: d.avoided.filter((i) => i.id !== id) }));
    setLimitError(false);
    setAnnouncement(`${name}을(를) 뺐어요.`);
  }

  return (
    <section>
      <StepHeading
        number={3}
        title={
          <>
            피하고 싶은 성분이
            <br />
            있나요?
          </>
        }
        description="기피 성분이 든 제품은 추천에서 제외됩니다."
      />

      <div className="mt-6">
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
            placeholder="성분명을 검색해 보세요 (예: 에탄올)"
            value={query}
            onChange={(e) => onQueryChange(e.target.value)}
            className="h-full min-w-0 flex-1 bg-transparent text-base text-ink outline-none placeholder:text-muted [&::-webkit-search-cancel-button]:hidden"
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
        <SearchResults search={search} addedIds={draft.avoided.map((i) => i.id)} onAdd={add} />
      </div>

      <h2 className="mt-6 text-sm font-bold text-muted">
        추가한 성분 <span className="font-normal">({draft.avoided.length} / {max})</span>
      </h2>
      {draft.avoided.length === 0 ? (
        <p className="mt-2 text-sm text-subtle">아직 추가한 성분이 없어요.</p>
      ) : (
        <ul className="mt-2 flex flex-wrap gap-2">
          {draft.avoided.map((item) => (
            <li key={item.id}>
              <span className="inline-flex min-h-11 items-center gap-1 rounded-full border border-danger/40 bg-danger-bg pr-1 pl-3.5 text-sm text-danger">
                {item.name}
                <button
                  type="button"
                  aria-label={`${item.name} 빼기`}
                  onClick={() => remove(item.id, item.name)}
                  className="inline-flex size-9 items-center justify-center rounded-full hover:bg-danger/10 focus-visible:outline-2 focus-visible:outline-danger"
                >
                  <Icon name="close" size={14} />
                </button>
              </span>
            </li>
          ))}
        </ul>
      )}
      <p aria-live="polite" className="sr-only">
        {announcement}
      </p>
      <p aria-live="polite" className="mt-2 text-sm text-danger empty:hidden">
        {limitError ? `기피 성분은 ${max}개까지 추가할 수 있어요. 다른 성분을 빼고 추가해 주세요.` : ""}
      </p>

      <div className="mt-6 flex gap-2 rounded-md bg-surface-muted px-4 py-3 text-sm text-muted">
        <Icon name="info" size={18} className="mt-0.5 shrink-0" />
        <p>
          잘 모르겠다면 건너뛰어도 괜찮아요.
          <br />
          나중에 마이에서 언제든 바꿀 수 있어요.
        </p>
      </div>
    </section>
  );
}

function SearchResults({
  search,
  addedIds,
  onAdd,
}: {
  search: SearchState;
  addedIds: number[];
  onAdd: (result: Result) => void;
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
        const added = addedIds.includes(result.id);
        return (
          <li key={result.id}>
            <button
              type="button"
              disabled={added}
              onClick={() => onAdd(result)}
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
              <span className={`shrink-0 text-sm font-bold ${added ? "text-subtle" : "text-brand"}`}>
                {added ? "추가됨" : "추가"}
              </span>
            </button>
          </li>
        );
      })}
    </ul>
  );
}
