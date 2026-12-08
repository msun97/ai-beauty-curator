import "server-only";

import { serverApi } from "@/lib/api/server";

import type { Comparison } from "./types";

/**
 * 비교 화면 (FR-CMP-02). 로그인 쿠키를 함께 보내 회원이면 궁합 결과와 기피 성분 표시가 더해진다.
 * 사람마다 다른 값이라 캐시하지 않는다 (serverFetch는 no-store). 실패는 그대로 던진다 (error.tsx가 다시 시도 화면을 보여준다).
 */
export function loadComparison(productIds: readonly number[]): Promise<Comparison> {
  return serverApi.get<Comparison>(`/api/compare?productIds=${productIds.join(",")}`);
}
