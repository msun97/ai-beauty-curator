"use client";

import { useEffect, useRef, useState } from "react";

import type { BadgeState } from "@/lib/compat/badgeState";
import { fetchCompatBadges } from "@/lib/compat/compatApi";
import type { CompatBadge } from "@/lib/compat/types";

/**
 * 이어 불러오는 제품 목록의 궁합 배지 (검색 제품 탭, 성분별 제품 목록 공용, FR-PRD-01).
 * - 첫 페이지 배지는 서버에서 받은 state로 시작한다 (initialIds: 서버가 이미 물어본 상품).
 * - 목록에 새 상품이 붙으면 아직 물어보지 않은 상품만 모아 브라우저에서 부른다.
 * - ready가 아니면(비회원·프로필 없음 등) 부르지 않는다. 비회원이 부르면 401이 로그인 만료 처리로 이어지기 때문.
 * - 배지를 못 불러와도 목록은 그대로 보여준다 (배지만 빠짐).
 */
export function useCompatBadges(
  state: BadgeState,
  initialIds: number[],
  productIds: number[],
): Record<number, CompatBadge> {
  const [badges, setBadges] = useState<Record<number, CompatBadge>>(state.kind === "ready" ? state.badges : {});
  const requested = useRef<Set<number> | null>(null);
  requested.current ??= new Set(initialIds);
  const ready = state.kind === "ready";
  const idsKey = productIds.join(",");

  useEffect(() => {
    if (!ready || !requested.current) return;
    const seen = requested.current;
    const missing = idsKey
      .split(",")
      .filter(Boolean)
      .map(Number)
      .filter((id) => !seen.has(id));
    if (missing.length === 0) return;
    for (const id of missing) seen.add(id);
    fetchCompatBadges(missing).then(
      (more) => setBadges((prev) => ({ ...prev, ...more })),
      () => undefined,
    );
  }, [ready, idsKey]);

  return badges;
}
