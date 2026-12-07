import { ApiError } from "@/lib/api/errors";

import type { CompatBadge } from "./types";

/**
 * 목록 카드에 궁합 배지를 붙일 수 있는 상태 (FR-REC-01).
 * - ready: 배지를 붙인다. badges는 상품 ID별 배지 (없는 상품은 배지 없이)
 * - guest: 비회원·로그인 만료 → 로그인 안내
 * - noProfile: 피부 프로필이 없음 → 프로필 입력 안내
 * - noConsent: 피부 정보 이용 동의를 철회함 → 동의 안내
 * - unavailable: 그 밖의 실패. 배지 없이 목록만 보여준다
 */
export type BadgeState =
  | { kind: "ready"; badges: Record<number, CompatBadge> }
  | { kind: "guest" | "noProfile" | "noConsent" | "unavailable" };

/** 배지 API 실패를 화면 상태로 바꾼다 */
export function badgeStateFromError(e: unknown): BadgeState {
  if (e instanceof ApiError) {
    if (e.status === 401) return { kind: "guest" };
    if (e.code === "SKIN_PROFILE_NOT_FOUND") return { kind: "noProfile" };
    if (e.code === "SKIN_DATA_CONSENT_REQUIRED") return { kind: "noConsent" };
  }
  return { kind: "unavailable" };
}
