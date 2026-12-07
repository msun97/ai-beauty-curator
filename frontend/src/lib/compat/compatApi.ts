import "client-only";

import { clientApi } from "@/lib/api/client";

import { BADGE_BATCH_SIZE } from "./constants";
import type { CompatBadge, CompatBadges } from "./types";

/**
 * 목록 카드의 궁합 배지 (로그인 필요). 없거나 숨긴 상품은 결과에 없다.
 * 50개가 넘으면 나눠서 부르고 상품 ID별로 모아 돌려준다.
 * 비회원이 부르면 401이 로그인 만료 처리로 이어지므로, 서버에서 ready 상태를 확인한 화면에서만 부른다.
 */
export async function fetchCompatBadges(productIds: number[]): Promise<Record<number, CompatBadge>> {
  const ids = [...new Set(productIds)];
  const result: Record<number, CompatBadge> = {};
  for (let i = 0; i < ids.length; i += BADGE_BATCH_SIZE) {
    const chunk = ids.slice(i, i + BADGE_BATCH_SIZE);
    const res = await clientApi.get<CompatBadges>(`/api/users/me/compat/badges?productIds=${chunk.join(",")}`);
    for (const item of res.items) result[item.productId] = item;
  }
  return result;
}
