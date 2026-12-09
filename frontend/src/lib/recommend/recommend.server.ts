import "server-only";

import { serverApi } from "@/lib/api/server";
import { compatGateFromError, type CompatGate } from "@/lib/compat/badgeState";

import type { Recommendation } from "./types";

/**
 * 추천 탭에 들어왔을 때의 상태.
 * - ready: 가장 최근 추천 (profileChanged·ruleChanged면 화면이 다시 추천받기를 권한다)
 * - none: 아직 이 카테고리로 추천받은 적이 없음 → 추천받기 버튼
 * - guest·noProfile·noConsent: 궁합과 같은 안내
 * - unavailable: 그 밖의 실패 (error에 원래 오류를 담아 문구와 추적 ID를 보여준다)
 */
export type RecommendationState =
  | { kind: "ready"; recommendation: Recommendation }
  | { kind: "none" }
  | { kind: Exclude<CompatGate, "notFound" | "unavailable"> }
  | { kind: "unavailable"; error: unknown };

/**
 * 가장 최근 추천 (다시 계산하지 않음, 로그인 쿠키로 서버에서). 카테고리를 빼면 전체.
 * 저장된 결과라도 숨긴 상품·프로필 변경 여부가 요청마다 달라져 캐시하지 않는다 (serverFetch는 no-store).
 * 없는 카테고리 코드는 400이라, 부르는 쪽이 알려진 카테고리만 넘긴다.
 */
export async function loadLatestRecommendation(category: string | null): Promise<RecommendationState> {
  const query = category ? `?category=${encodeURIComponent(category)}` : "";
  try {
    return {
      kind: "ready",
      recommendation: await serverApi.get<Recommendation>(`/api/users/me/recommendations/latest${query}`),
    };
  } catch (e) {
    const gate = compatGateFromError(e);
    // 프로필 없음은 code로 먼저 걸러지므로, 남은 404는 "아직 추천받은 적 없음"이다
    if (gate === "notFound") return { kind: "none" };
    return gate === "unavailable" ? { kind: "unavailable", error: e } : { kind: gate };
  }
}
