import "server-only";

import { serverApi } from "@/lib/api/server";

import { compatGateFromError, type CompatGate } from "./badgeState";
import type { CompatResult } from "./types";

/**
 * 상품 하나의 궁합 상태.
 * unavailable이면 error에 원래 오류를 담아, 궁합 상세 화면이 오류 문구와 추적 ID를 보여줄 수 있게 한다.
 */
export type CompatState =
  | { kind: "ready"; result: CompatResult }
  // 안내 상태마다 따로 둬야 kind로 하나씩 걸러낸 뒤 ready의 result를 쓸 수 있다
  | { [K in Exclude<CompatGate, "unavailable">]: { kind: K } }[Exclude<CompatGate, "unavailable">]
  | { kind: "unavailable"; error: unknown };

/**
 * 상품 상세의 궁합 박스·궁합 상세 (로그인 쿠키로 서버에서). 비회원이면 guest.
 * 저장하지 않고 요청마다 계산하는 값이라 캐시하지 않는다 (serverFetch는 no-store) → 프로필을 고치면 바로 바뀐다 (FR-PRF-04).
 */
export async function loadCompat(productId: number): Promise<CompatState> {
  try {
    return { kind: "ready", result: await serverApi.get<CompatResult>(`/api/users/me/compat/products/${productId}`) };
  } catch (e) {
    const gate = compatGateFromError(e);
    return gate === "unavailable" ? { kind: "unavailable", error: e } : { kind: gate };
  }
}
