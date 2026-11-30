import type { Metadata } from "next";
import { Suspense } from "react";

import { parseSearchParams } from "@/lib/search/params";

import { RecentSearches } from "./RecentSearches";
import { SearchBox } from "./SearchBox";
import { SearchResults } from "./SearchResults";

export const metadata: Metadata = { title: "검색" };

/**
 * 검색 (FR-SRC-01~04). 검색어·탭·필터는 주소에 있다 (lib/search/params).
 * 주소(searchParams)를 읽는 부분은 <Suspense> 안에 둬서, 화면 뼈대는 링크마다 공유되고 바로 보인다 (cacheComponents).
 */
export default function SearchPage(props: PageProps<"/search">) {
  return (
    <main className="flex flex-1 flex-col px-screen pt-6 pb-8">
      <h1 className="sr-only">검색</h1>
      <Suspense fallback={<SearchBoxSkeleton />}>
        <SearchContent searchParams={props.searchParams} />
      </Suspense>
    </main>
  );
}

async function SearchContent({ searchParams }: Pick<PageProps<"/search">, "searchParams">) {
  const params = parseSearchParams(await searchParams);
  return (
    <>
      <SearchBox initialQuery={params.q} tab={params.tab} />
      {params.q ? (
        // 검색창은 바로 보이고 결과만 불러오는 동안 자리 표시를 둔다
        <Suspense key={JSON.stringify(params)} fallback={<ResultsSkeleton />}>
          <SearchResults params={params} />
        </Suspense>
      ) : (
        <RecentSearches />
      )}
    </>
  );
}

function SearchBoxSkeleton() {
  return <div aria-hidden="true" className="h-12 rounded-md bg-surface-muted" />;
}

function ResultsSkeleton() {
  return (
    <div aria-busy="true" aria-label="검색 결과를 불러오는 중" className="mt-4 flex flex-col gap-3">
      <div className="h-11 border-b border-line" />
      {[0, 1, 2].map((i) => (
        <div key={i} className="h-28 animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
      ))}
    </div>
  );
}
