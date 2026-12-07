import { ApiError } from "@/lib/api/errors";

import type { CompatBadge } from "./types";

/**
 * 궁합을 보여줄 수 없는 이유 (배지·궁합 박스·궁합 상세가 함께 쓴다, FR-REC-01).
 * - guest: 비회원·로그인 만료 → 로그인 안내
 * - noProfile: 피부 프로필이 없음 → 프로필 입력 안내
 * - noConsent: 피부 정보 이용 동의를 철회함 → 동의 안내
 * - notFound: 상품이 없거나 숨겨짐 (상품 하나를 부를 때만)
 * - unavailable: 그 밖의 실패
 */
export type CompatGate = "guest" | "noProfile" | "noConsent" | "notFound" | "unavailable";

/** 궁합 API 실패를 화면 상태로 바꾼다 */
export function compatGateFromError(e: unknown): CompatGate {
  if (e instanceof ApiError) {
    if (e.status === 401) return "guest";
    if (e.code === "SKIN_PROFILE_NOT_FOUND") return "noProfile";
    if (e.code === "SKIN_DATA_CONSENT_REQUIRED") return "noConsent";
    if (e.status === 404) return "notFound";
  }
  return "unavailable";
}

/**
 * 목록 카드에 궁합 배지를 붙일 수 있는 상태.
 * ready면 badges(상품 ID별 배지, 없는 상품은 배지 없이)를 붙이고, 아니면 배지 없이 목록만 보여주며 이유에 맞는 안내를 띄운다.
 */
export type BadgeState =
  | { kind: "ready"; badges: Record<number, CompatBadge> }
  | { kind: Exclude<CompatGate, "notFound"> };

/** 배지 API 실패를 화면 상태로 바꾼다 (목록에는 "상품 없음"이 없으므로 unavailable로 본다) */
export function badgeStateFromError(e: unknown): BadgeState {
  const gate = compatGateFromError(e);
  return { kind: gate === "notFound" ? "unavailable" : gate };
}
