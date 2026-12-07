import "client-only";

import { clientApi } from "@/lib/api/client";

import type { CompatBadge, CompatBadges } from "./types";

/** 한 번에 요청할 수 있는 상품 수 (백엔드 CompatController.badges: 1~50개) */
export const BADGE_BATCH_SIZE = 50;

/**
 * 목록 카드의 궁합 배지 (로그인 필요). 없거나 숨긴 상품은 결과에 없다.
 * 50개가 넘으면 나눠서 부르고 상품 ID별로 모아 돌려준다.
 */
export async function fetchCompatBadges(productIds: number[]): Promise<Map<number, CompatBadge>> {
  const ids = [...new Set(productIds)];
  const result = new Map<number, CompatBadge>();
  for (let i = 0; i < ids.length; i += BADGE_BATCH_SIZE) {
    const chunk = ids.slice(i, i + BADGE_BATCH_SIZE);
    const res = await clientApi.get<CompatBadges>(`/api/users/me/compat/badges?productIds=${chunk.join(",")}`);
    for (const item of res.items) result.set(item.productId, item);
  }
  return result;
}
