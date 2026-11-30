import "server-only";

import { cacheLife } from "next/cache";

import { API_BASE_URL } from "@/lib/api/backend";
import { toApiError } from "@/lib/api/errors";
import type { Page, ProductCard, ProductSort } from "@/lib/search/types";

import { ingredientProductsPath } from "./paths";
import type { IngredientDetail } from "./types";

/**
 * 성분 상세 (FR-ING-01). 누가 보든 같은 공개 정보라 로그인 쿠키 없이 불러오고 몇 분간 캐시한다.
 * 없는 성분이면 null. 그 밖의 실패는 캐시하지 않고 그대로 던진다.
 */
export async function getIngredient(ingredientId: number): Promise<IngredientDetail | null> {
  "use cache";
  cacheLife("minutes");
  const res = await fetch(`${API_BASE_URL}/api/ingredients/${ingredientId}`, { signal: AbortSignal.timeout(5_000) });
  if (res.status === 404) return null;
  if (!res.ok) throw await toApiError(res);
  return (await res.json()) as IngredientDetail;
}

/** 이 성분이 들어간 상품의 첫 페이지 (서버에서 그릴 때). 다음 페이지는 브라우저에서 이어 불러온다 */
export async function getIngredientProducts(ingredientId: number, sort: ProductSort): Promise<Page<ProductCard>> {
  "use cache";
  cacheLife("minutes");
  const res = await fetch(`${API_BASE_URL}${ingredientProductsPath(ingredientId, sort, 0)}`, {
    signal: AbortSignal.timeout(5_000),
  });
  if (!res.ok) throw await toApiError(res);
  return (await res.json()) as Page<ProductCard>;
}
