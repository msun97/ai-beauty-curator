"use client";

import { useRouter } from "next/navigation";
import { useEffect, useId, useRef, useState, type FormEvent, type KeyboardEvent } from "react";

import { Icon } from "@/components/ui/Icon";
import { parseSearchParams, SEARCH_QUERY_MAX_LENGTH, searchPagePath, type SearchTab } from "@/lib/search/params";
import { addRecentSearch } from "@/lib/search/recentSearches";
import { searchApi } from "@/lib/search/searchApi";
import type { Autocomplete } from "@/lib/search/types";

const DEBOUNCE_MS = 200;

type Option = {
  id: string;
  group: string;
  label: string;
  detail?: string;
  href: string;
  recentQuery: string;
};

function toOptions(data: Autocomplete): Option[] {
  return [
    ...data.products.map((p) => ({
      id: `product-${p.id}`,
      group: "제품",
      label: p.name,
      detail: p.brandName,
      href: `/products/${p.id}`,
      recentQuery: p.name,
    })),
    ...data.brands.map((b) => ({
      id: `brand-${b.id}`,
      group: "브랜드",
      label: b.name,
      href: searchPagePath({ ...parseSearchParams({}), q: b.name }),
      recentQuery: b.name,
    })),
    ...data.ingredients.map((i) => ({
      id: `ingredient-${i.id}`,
      group: "성분",
      label: i.standardName,
      detail: i.matchedAlias ? `'${i.matchedAlias}'(으)로 찾은 성분` : undefined,
      href: `/ingredients/${i.id}`,
      recentQuery: i.standardName,
    })),
  ];
}

/**
 * 검색창 + 자동완성 (FR-SRC-01, 04).
 * - 입력을 멈추고 0.2초 뒤 자동완성을 요청하고, 새 입력이 오면 이전 요청은 취소한다.
 * - 콤보박스 패턴: 위·아래 키로 고르고 Enter로 이동, Esc로 닫기. 스크린 리더가 고른 항목을 읽는다.
 * - Enter(고른 항목 없음)나 검색 버튼은 검색 결과로 이동하며 필터는 초기화하고 탭은 유지한다.
 */
export function SearchBox({ initialQuery, tab }: { initialQuery: string; tab: SearchTab }) {
  const router = useRouter();
  const [query, setQuery] = useState(initialQuery);
  const [options, setOptions] = useState<Option[]>([]);
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(-1);
  const input = useRef<HTMLInputElement>(null);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const request = useRef<AbortController | null>(null);
  const listId = useId();

  // 다른 화면에서 검색어가 바뀌어 들어오면(뒤로 가기, 최근 검색어 누르기) 입력란도 맞춘다
  const [lastInitial, setLastInitial] = useState(initialQuery);
  if (lastInitial !== initialQuery) {
    setLastInitial(initialQuery);
    setQuery(initialQuery);
    setOpen(false);
  }

  useEffect(
    () => () => {
      if (timer.current) clearTimeout(timer.current);
      request.current?.abort();
    },
    [],
  );

  function requestSuggestions(value: string) {
    if (timer.current) clearTimeout(timer.current);
    request.current?.abort();
    const q = value.trim();
    if (!q) {
      setOptions([]);
      setOpen(false);
      return;
    }
    timer.current = setTimeout(async () => {
      const controller = new AbortController();
      request.current = controller;
      try {
        const next = toOptions(await searchApi.autocomplete(q, controller.signal));
        if (controller.signal.aborted) return;
        setOptions(next);
        setActive(-1);
        setOpen(next.length > 0);
      } catch {
        // 자동완성은 보조 기능이라 실패해도 조용히 닫는다 (검색은 그대로 가능)
        if (!controller.signal.aborted) setOpen(false);
      }
    }, DEBOUNCE_MS);
  }

  function go(href: string, recentQuery: string) {
    addRecentSearch(recentQuery);
    setOpen(false);
    router.push(href);
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const q = query.trim();
    if (!q) {
      input.current?.focus();
      return;
    }
    if (timer.current) clearTimeout(timer.current);
    request.current?.abort();
    go(searchPagePath({ ...parseSearchParams({}), q, tab }), q);
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "Escape") {
      setOpen(false);
      return;
    }
    if (!open || options.length === 0) return;
    if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      event.preventDefault();
      // -1(아무것도 고르지 않음)을 포함해 위아래로 돈다: -1 → 0 → … → 마지막 → -1
      const step = event.key === "ArrowDown" ? 1 : -1;
      const positions = options.length + 1;
      setActive((i) => ((((i + 1 + step) % positions) + positions) % positions) - 1);
    } else if (event.key === "Enter" && active >= 0 && active < options.length) {
      event.preventDefault();
      go(options[active].href, options[active].recentQuery);
    }
  }

  const activeOption = active >= 0 && active < options.length ? options[active] : null;

  return (
    <form role="search" onSubmit={submit} className="relative">
      <label htmlFor={`${listId}-input`} className="sr-only">
        제품, 브랜드, 성분 검색
      </label>
      <div className="flex h-12 items-center gap-2 rounded-md bg-surface-muted pr-1 pl-4 focus-within:outline-2 focus-within:outline-brand">
        <Icon name="search" size={20} className="shrink-0 text-subtle" />
        <input
          ref={input}
          id={`${listId}-input`}
          type="search"
          role="combobox"
          aria-expanded={open}
          aria-controls={listId}
          aria-autocomplete="list"
          aria-activedescendant={activeOption ? `${listId}-${activeOption.id}` : undefined}
          enterKeyHint="search"
          autoComplete="off"
          maxLength={SEARCH_QUERY_MAX_LENGTH}
          placeholder="제품, 브랜드, 성분 검색"
          value={query}
          onChange={(e) => {
            setQuery(e.target.value);
            requestSuggestions(e.target.value);
          }}
          onKeyDown={onKeyDown}
          onFocus={() => options.length > 0 && query.trim() && setOpen(true)}
          onBlur={() => setOpen(false)}
          className="h-full min-w-0 flex-1 bg-transparent text-input text-ink outline-none placeholder:text-muted [&::-webkit-search-cancel-button]:hidden"
        />
        {query && (
          <button
            type="button"
            aria-label="검색어 지우기"
            onClick={() => {
              setQuery("");
              setOptions([]);
              setOpen(false);
              input.current?.focus();
            }}
            className="flex size-11 shrink-0 items-center justify-center rounded-md text-subtle hover:text-ink focus-visible:outline-2 focus-visible:outline-brand"
          >
            <Icon name="close" size={18} />
          </button>
        )}
      </div>

      <ul
        id={listId}
        role="listbox"
        aria-label="자동완성"
        hidden={!open}
        className="absolute inset-x-0 top-full z-20 mt-1.5 max-h-[60dvh] overflow-y-auto rounded-md border border-line bg-surface py-1 shadow-card"
      >
        {options.map((option, index) => (
          <li
            key={option.id}
            id={`${listId}-${option.id}`}
            role="option"
            aria-selected={index === active}
            // 입력란의 blur보다 먼저 처리되도록 mousedown에서 이동한다
            onMouseDown={(e) => {
              e.preventDefault();
              go(option.href, option.recentQuery);
            }}
            onMouseEnter={() => setActive(index)}
            className={`flex min-h-11 cursor-pointer items-center gap-3 px-4 py-2 ${index === active ? "bg-surface-muted" : ""}`}
          >
            <span className="w-10 shrink-0 text-xs text-muted">{option.group}</span>
            <span className="min-w-0 flex-1">
              <span className="block truncate text-sm text-ink">{option.label}</span>
              {option.detail && <span className="block truncate text-xs text-muted">{option.detail}</span>}
            </span>
          </li>
        ))}
      </ul>
    </form>
  );
}
