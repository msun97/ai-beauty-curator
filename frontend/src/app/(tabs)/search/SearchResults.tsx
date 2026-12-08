import Link from "next/link";

import { buttonClassName } from "@/components/ui/Button";
import { Icon } from "@/components/ui/Icon";
import { TraceId } from "@/components/ui/TraceId";
import { ApiError, describeError } from "@/lib/api/errors";
import { serverApi } from "@/lib/api/server";
import type { BadgeState } from "@/lib/compat/badgeState";
import { loadBadgeState } from "@/lib/compat/badges.server";
import { loadPreferenceState } from "@/lib/search/preferences.server";
import { searchApiPath, searchPagePath, type SearchParams, type SearchTab } from "@/lib/search/params";
import type { Category, PreferenceState, SearchResult } from "@/lib/search/types";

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
  let preferenceState: PreferenceState = { kind: "guest" };
  try {
    [loaded, categories, preferenceState] = await Promise.all([
      load(params),
      params.tab === "products" ? loadCategories() : [],
      params.tab === "ingredients" ? loadPreferenceState() : ({ kind: "guest" } as const),
    ]);
  } catch (e) {
    // 화면 전체용 ErrorState(<main>, h1)는 이 화면 안에 넣을 수 없어 검색 결과 자리에 맞는 안내를 둔다
    const { message, traceId } = describeError(e);
    return (
      <div role="alert" className="mt-8 flex flex-col items-center rounded-card bg-surface-muted px-5 py-8 text-center">
        <Icon name="alert" size={28} className="text-danger" />
        <h2 className="mt-3 text-base font-bold text-ink">검색 결과를 불러오지 못했어요</h2>
        <p className="mt-1.5 text-sm text-muted">{message}</p>
        <TraceId value={traceId} className="mt-2" />
        <a href={searchPagePath(params)} className={buttonClassName("secondary", "mt-5")}>
          다시 시도
        </a>
      </div>
    );
  }
  const { result } = loaded;
  // 궁합 배지는 결과 상품이 정해진 뒤에 부른다. 못 불러와도 결과는 그대로 보여준다 (loadBadgeState는 던지지 않음)
  const badgeIds = [...result.products.items, ...result.suggestions].map((p) => p.id);
  const badgeState: BadgeState =
    params.tab === "products" ? await loadBadgeState(badgeIds) : { kind: "unavailable" };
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
          badgeState={badgeState}
          badgeIds={badgeIds}
        />
      ) : (
        <IngredientResults
          key={result.query}
          query={result.query}
          ingredients={result.ingredients}
          preferences={preferenceState.kind === "member" ? preferenceState.preferences : null}
          signedIn={preferenceState.kind !== "guest"}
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
