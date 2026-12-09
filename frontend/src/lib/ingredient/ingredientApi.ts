import "client-only";

import { clientApi } from "@/lib/api/client";
import type { Page, ProductCard, ProductSort } from "@/lib/search/types";

import { ingredientProductsPath } from "./paths";

/** 브라우저에서 부르는 성분 관련 API (다음 페이지 이어 불러오기) */
export const ingredientApi = {
  products: (ingredientId: number, sort: ProductSort, page: number) =>
    clientApi.get<Page<ProductCard>>(ingredientProductsPath(ingredientId, sort, page)),
};
