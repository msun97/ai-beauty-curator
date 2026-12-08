import "server-only";

import { cacheLife } from "next/cache";

import { API_BASE_URL } from "@/lib/api/backend";
import { toApiError } from "@/lib/api/errors";

import type { ReviewSummary } from "./types";

/**
 * 상품 리뷰 세 줄 요약 (FR-REV-03·04·05). 누가 보든 같은 공개 정보라 로그인 쿠키 없이 불러오고 몇 분간 캐시한다
 * (요약은 분석 배치가 돌 때만 바뀐다). 요약이 없어도 200이고 status로 까닭을 알린다.
 * 없거나 숨긴 상품이면 null. 그 밖의 실패는 캐시하지 않고 그대로 던진다.
 */
export async function getReviewSummary(productId: number): Promise<ReviewSummary | null> {
  "use cache";
  cacheLife("minutes");
  const res = await fetch(`${API_BASE_URL}/api/products/${productId}/reviews/summary`, {
    signal: AbortSignal.timeout(5_000),
  });
  if (res.status === 404) return null;
  if (!res.ok) throw await toApiError(res);
  return (await res.json()) as ReviewSummary;
}
