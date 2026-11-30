import type { ProductSort } from "@/lib/search/types";

/** 성분별 상품 목록 한 번에 불러올 개수 */
export const INGREDIENT_PRODUCTS_PAGE_SIZE = 20;

/** 이 성분이 들어간 상품 목록 API 주소 (서버·브라우저 공용) */
export function ingredientProductsPath(ingredientId: number, sort: ProductSort, page: number): string {
  const query = new URLSearchParams({ sort, page: String(page), size: String(INGREDIENT_PRODUCTS_PAGE_SIZE) });
  return `/api/ingredients/${ingredientId}/products?${query.toString()}`;
}

const SORTS: readonly ProductSort[] = ["POPULAR", "LATEST", "PRICE_ASC", "PRICE_DESC"];

/** 주소의 정렬값. 잘못된 값이면 인기순 */
export function parseSort(raw: string | string[] | undefined): ProductSort {
  const value = Array.isArray(raw) ? raw[0] : raw;
  return value && (SORTS as readonly string[]).includes(value) ? (value as ProductSort) : "POPULAR";
}
