import "server-only";

import { cacheLife } from "next/cache";

import { API_BASE_URL } from "@/lib/api/backend";
import { toApiError } from "@/lib/api/errors";

import type { ProductDetail } from "./types";

/**
 * 상품 상세 (FR-PRD-02). 누가 보든 같은 공개 정보라 로그인 쿠키 없이 불러오고 몇 분간 캐시한다
 * (화면 제목과 본문이 같은 요청을 함께 쓰고, 링크 미리 불러오기에도 포함될 수 있다).
 * 없거나 숨긴 상품이면 null. 그 밖의 실패는 캐시하지 않고 그대로 던진다.
 */
export async function getProduct(productId: number): Promise<ProductDetail | null> {
  "use cache";
  cacheLife("minutes");
  const res = await fetch(`${API_BASE_URL}/api/products/${productId}`, { signal: AbortSignal.timeout(5_000) });
  if (res.status === 404) return null;
  if (!res.ok) throw await toApiError(res);
  return (await res.json()) as ProductDetail;
}
