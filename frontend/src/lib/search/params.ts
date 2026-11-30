import type { ProductSort } from "./types";

/**
 * 검색 상태(검색어·탭·필터)는 주소에 담는다 (/search?q=…&tab=ingredients&category=SERUM…).
 * 뒤로 가기·새로고침·공유해도 같은 결과가 보이고, 서버 컴포넌트가 첫 페이지를 바로 그릴 수 있다.
 */

export const SEARCH_QUERY_MAX_LENGTH = 100; // 백엔드 SearchController.MAX_QUERY_LENGTH
export const SEARCH_PAGE_SIZE = 20;

export type SearchTab = "products" | "ingredients";

export type SearchParams = {
  q: string;
  tab: SearchTab;
  category: string | null;
  brandId: number | null;
  minPrice: number | null;
  maxPrice: number | null;
  excludeAvoided: boolean;
  sort: ProductSort;
};

const SORTS: readonly ProductSort[] = ["POPULAR", "LATEST", "PRICE_ASC", "PRICE_DESC"];
const CODE = /^[A-Z_]{1,30}$/;

type RawParams = Record<string, string | string[] | undefined> | URLSearchParams;

function read(raw: RawParams, key: string): string | undefined {
  if (raw instanceof URLSearchParams) return raw.get(key) ?? undefined;
  const value = raw[key];
  return Array.isArray(value) ? value[0] : value;
}

function nonNegativeInt(value: string | undefined): number | null {
  if (value === undefined || !/^\d{1,9}$/.test(value)) return null;
  return Number(value);
}

/** 주소의 값을 검색 상태로 바꾼다. 잘못된 값은 버린다 (백엔드 400을 피하고 기본값으로 보여줌) */
export function parseSearchParams(raw: RawParams): SearchParams {
  const q = (read(raw, "q") ?? "").trim().slice(0, SEARCH_QUERY_MAX_LENGTH);
  const category = read(raw, "category");
  const sort = read(raw, "sort") as ProductSort | undefined;
  return {
    q,
    tab: read(raw, "tab") === "ingredients" ? "ingredients" : "products",
    category: category && CODE.test(category) ? category : null,
    brandId: nonNegativeInt(read(raw, "brandId")),
    minPrice: nonNegativeInt(read(raw, "minPrice")),
    maxPrice: nonNegativeInt(read(raw, "maxPrice")),
    excludeAvoided: read(raw, "excludeAvoided") === "true",
    sort: sort && SORTS.includes(sort) ? sort : "POPULAR",
  };
}

/** 화면 주소. 기본값인 항목은 넣지 않아 주소를 짧게 둔다 */
export function searchPagePath(params: SearchParams): string {
  const query = new URLSearchParams();
  if (params.q) query.set("q", params.q);
  if (params.tab === "ingredients") query.set("tab", "ingredients");
  appendFilters(query, params);
  const text = query.toString();
  return text ? `/search?${text}` : "/search";
}

/** 백엔드 검색 API 주소 (탭은 화면 전용이라 보내지 않는다) */
export function searchApiPath(params: SearchParams, page: number): string {
  const query = new URLSearchParams({ q: params.q });
  appendFilters(query, params);
  query.set("page", String(page));
  query.set("size", String(SEARCH_PAGE_SIZE));
  return `/api/search?${query.toString()}`;
}

function appendFilters(query: URLSearchParams, params: SearchParams) {
  if (params.category) query.set("category", params.category);
  if (params.brandId !== null) query.set("brandId", String(params.brandId));
  if (params.minPrice !== null) query.set("minPrice", String(params.minPrice));
  if (params.maxPrice !== null) query.set("maxPrice", String(params.maxPrice));
  if (params.excludeAvoided) query.set("excludeAvoided", "true");
  if (params.sort !== "POPULAR") query.set("sort", params.sort);
}

/** 켜져 있는 필터 수 (필터 버튼에 숫자로 표시). 카테고리는 칩으로 따로 보여서 세지 않는다 */
export function activeFilterCount(params: SearchParams): number {
  return [params.brandId !== null, params.minPrice !== null || params.maxPrice !== null].filter(Boolean).length;
}
