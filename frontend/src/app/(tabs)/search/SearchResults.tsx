import Link from "next/link";

import { ErrorState } from "@/components/ui/ErrorState";
import { ApiError, describeError } from "@/lib/api/errors";
import { serverApi } from "@/lib/api/server";
import { searchApiPath, searchPagePath, type SearchParams, type SearchTab } from "@/lib/search/params";
import type { Category, IngredientPreferences, SearchResult } from "@/lib/search/types";

import { IngredientResults } from "./IngredientResults";
import { ProductResults } from "./ProductResults";

type Loaded = {
  result: SearchResult;
  params: SearchParams;
  loginRequired: boolean;
};

/** 카테고리 칩 목록. 못 불러와도 검색은 보여준다 (칩만 숨김) */
async function loadCategories(): Promise<Category[]> {
  try {
    return await serverApi.get<Category[]>("/api/categories");
  } catch {
    return [];
  }
}

/**
 * 내 선호·기피 성분 (성분 탭 태그용). 비회원·로그인 만료면 null.
 * 브라우저에서 부르면 비회원의 401이 "로그인 만료" 처리로 이어지므로 서버에서 미리 불러온다.
 */
async function loadPreferences(): Promise<IngredientPreferences | null> {
  try {
    return await serverApi.get<IngredientPreferences>("/api/users/me/ingredient-preferences");
  } catch {
    return null;
  }
}

/**
 * 첫 페이지를 서버에서 불러온다. "기피 성분 제외"는 로그인해야 쓸 수 있어,
 * 비회원(또는 로그인 만료)이면 그 필터를 빼고 다시 불러온 뒤 로그인 안내를 띄운다.
 */
async function load(params: SearchParams): Promise<Loaded> {
  try {
    return {
      result: await serverApi.get<SearchResult>(searchApiPath(params, 0)),
      params,
      loginRequired: false,
    };
  } catch (e) {
    if (e instanceof ApiError && e.status === 401 && params.excludeAvoided) {
      const withoutFilter = { ...params, excludeAvoided: false };
      return {
        result: await serverApi.get<SearchResult>(searchApiPath(withoutFilter, 0)),
        params: withoutFilter,
        loginRequired: true,
      };
    }
    throw e;
  }
}

/** 검색 결과: 제품·성분 탭과 각 목록 (FR-SRC-01) */
export async function SearchResults({ params }: { params: SearchParams }) {
  let loaded: Loaded;
  let categories: Category[] = [];
  let preferences: IngredientPreferences | null = null;
  try {
    [loaded, categories, preferences] = await Promise.all([
      load(params),
      params.tab === "products" ? loadCategories() : [],
      params.tab === "ingredients" ? loadPreferences() : null,
    ]);
  } catch (e) {
    const { message, traceId } = describeError(e);
    return (
      <div className="mt-8">
        <ErrorState title="검색 결과를 불러오지 못했어요" description={message} traceId={traceId} />
      </div>
    );
  }
  const { result } = loaded;
  const productCount = `${result.products.items.length}${result.products.hasNext ? "+" : ""}`;

  return (
    <>
      <nav aria-label="검색 결과 종류" className="mt-4 grid grid-cols-2 border-b border-line">
        <TabLink params={loaded.params} tab="products" label="제품" count={productCount} />
        <TabLink params={loaded.params} tab="ingredients" label="성분" count={String(result.ingredients.length)} />
      </nav>
      {params.tab === "products" ? (
        <ProductResults
          // 검색어·필터가 바뀌면 목록 상태(이어 불러온 페이지)를 처음부터 다시 시작한다
          key={searchApiPath(loaded.params, 0)}
          params={loaded.params}
          initial={result}
          categories={categories}
          loginRequired={loaded.loginRequired}
        />
      ) : (
        <IngredientResults
          key={result.query}
          query={result.query}
          ingredients={result.ingredients}
          preferences={preferences}
        />
      )}
    </>
  );
}

function TabLink({
  params,
  tab,
  label,
  count,
}: {
  params: SearchParams;
  tab: SearchTab;
  label: string;
  count: string;
}) {
  const current = params.tab === tab;
  return (
    <Link
      href={searchPagePath({ ...params, tab })}
      replace
      scroll={false}
      aria-current={current ? "page" : undefined}
      className={`relative flex min-h-11 items-center justify-center gap-1 text-base focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brand ${
        current
          ? "font-bold text-ink after:absolute after:inset-x-0 after:-bottom-px after:h-0.5 after:bg-brand"
          : "text-muted"
      }`}
    >
      {label}
      <span className="font-display text-sm text-brand">{count}</span>
    </Link>
  );
}
