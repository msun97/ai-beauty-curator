import "server-only";

import { serverApi } from "@/lib/api/server";

import { BADGE_BATCH_SIZE } from "./constants";
import { badgeStateFromError, type BadgeState } from "./badgeState";
import type { CompatBadge, CompatBadges } from "./types";

/**
 * 첫 페이지 카드의 궁합 배지 (로그인 쿠키로 서버에서). 비회원이면 guest.
 * 브라우저에서 부르면 비회원의 401이 "로그인 만료" 처리(로그인 화면으로 이동)로 이어지므로 서버에서 상태를 정한다.
 */
export async function loadBadgeState(productIds: number[]): Promise<BadgeState> {
  const ids = [...new Set(productIds)].slice(0, BADGE_BATCH_SIZE);
  if (ids.length === 0) return { kind: "unavailable" };
  try {
    const res = await serverApi.get<CompatBadges>(`/api/users/me/compat/badges?productIds=${ids.join(",")}`);
    const badges: Record<number, CompatBadge> = {};
    for (const item of res.items) badges[item.productId] = item;
    return { kind: "ready", badges };
  } catch (e) {
    return badgeStateFromError(e);
  }
}
