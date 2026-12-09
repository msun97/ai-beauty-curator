import "client-only";

import { clientApi } from "@/lib/api/client";

import { trendApiPath } from "./paths";
import type { TrendIngredient, TrendPage, TrendProduct } from "./types";

/** 브라우저에서 부르는 트렌드 API (다음 페이지 이어 불러오기). 첫 응답의 snapshotId로 같은 순위를 이어 받는다 */
export const trendApi = {
  products: (page: number, snapshotId: number) =>
    clientApi.get<TrendPage<TrendProduct>>(trendApiPath("products", page, snapshotId)),

  ingredients: (page: number, snapshotId: number) =>
    clientApi.get<TrendPage<TrendIngredient>>(trendApiPath("ingredients", page, snapshotId)),
};
