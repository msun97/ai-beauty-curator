"use client";

import Link from "next/link";
import { useSyncExternalStore } from "react";

import { Icon } from "@/components/ui/Icon";
import { parseSearchParams, searchPagePath } from "@/lib/search/params";
import {
  clearRecentSearches,
  readRecentSearches,
  removeRecentSearch,
  serverRecentSearches,
  subscribeRecentSearches,
} from "@/lib/search/recentSearches";

/**
 * 검색 첫 화면의 최근 검색어 (FR-SRC-04). 이 기기에 저장된 것만 보여준다.
 * 서버에서 그릴 때는 저장소를 모르니 비워 두고, 브라우저에서 채운다.
 * "지금 많이 찾아봐요"(인기 검색어)는 검색어 트렌드 수집(5주차)이 생기면 추가한다.
 */
export function RecentSearches() {
  const recent = useSyncExternalStore(subscribeRecentSearches, readRecentSearches, serverRecentSearches);

  return (
    <section aria-labelledby="recent-searches" className="mt-7">
      <div className="flex items-center justify-between">
        <h2 id="recent-searches" className="text-base font-bold">
          최근 검색어
        </h2>
        {recent.length > 0 && (
          <button
            type="button"
            onClick={clearRecentSearches}
            className="inline-flex min-h-11 items-center px-1 text-sm text-muted hover:text-ink focus-visible:outline-2 focus-visible:outline-brand"
          >
            전체 삭제
          </button>
        )}
      </div>
      {recent.length === 0 ? (
        <p className="mt-3 text-sm text-muted">최근 검색한 기록이 없어요.</p>
      ) : (
        <ul className="mt-2 flex flex-wrap gap-2">
          {recent.map((query) => (
            <li
              key={query}
              className="inline-flex min-h-11 items-center rounded-full border border-line-strong bg-surface pl-3.5"
            >
              <Link
                href={searchPagePath({ ...parseSearchParams({}), q: query })}
                className="max-w-[12rem] truncate py-2 text-sm text-ink focus-visible:outline-2 focus-visible:outline-brand"
              >
                {query}
              </Link>
              <button
                type="button"
                aria-label={`최근 검색어 ${query} 삭제`}
                onClick={() => removeRecentSearch(query)}
                className="flex size-11 items-center justify-center rounded-full text-subtle hover:text-ink focus-visible:outline-2 focus-visible:outline-brand"
              >
                <Icon name="close" size={14} />
              </button>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
