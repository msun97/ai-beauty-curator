import "server-only";

import { cacheLife } from "next/cache";

import { API_BASE_URL } from "@/lib/api/backend";
import { toApiError } from "@/lib/api/errors";

import { trendApiPath } from "./paths";
import type { TrendCriteria, TrendIngredient, TrendPage, TrendProduct, TrendTab } from "./types";

/**
 * 트렌드 순위의 첫 페이지 (서버에서 그릴 때). 누가 보든 같은 공개 정보라 로그인 쿠키 없이 불러오고 몇 분간 캐시한다.
 * 스냅샷은 주 1회 바뀌므로 캐시가 몇 분 늦어도 문제없다. 다음 페이지는 브라우저에서 이어 불러온다.
 */
async function getTrendPage<T>(tab: TrendTab): Promise<TrendPage<T>> {
  "use cache";
  cacheLife("minutes");
  const res = await fetch(`${API_BASE_URL}${trendApiPath(tab, 0)}`, { signal: AbortSignal.timeout(5_000) });
  if (!res.ok) throw await toApiError(res);
  return (await res.json()) as TrendPage<T>;
}

export const getTrendProducts = () => getTrendPage<TrendProduct>("products");

export const getTrendIngredients = () => getTrendPage<TrendIngredient>("ingredients");

/** 순위 산정 기준 (FR-TRD-04) */
export async function getTrendCriteria(): Promise<TrendCriteria> {
  "use cache";
  cacheLife("minutes");
  const res = await fetch(`${API_BASE_URL}/api/trends/criteria`, { signal: AbortSignal.timeout(5_000) });
  if (!res.ok) throw await toApiError(res);
  return (await res.json()) as TrendCriteria;
}
