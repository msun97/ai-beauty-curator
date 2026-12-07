import "client-only";

import { clientApi } from "@/lib/api/client";

import type { Recommendation } from "./types";

/**
 * 지금 프로필로 새로 추천받는다 (계산할 때마다 저장되고, 회원별 최근 10회분만 남는다). 카테고리를 빼면 전체.
 * 로그인·프로필·동의를 서버에서 확인한 화면에서만 부른다 (비회원이 부르면 401이 로그인 만료 처리로 이어진다).
 */
export async function requestRecommendation(category: string | null): Promise<Recommendation> {
  const query = category ? `?category=${encodeURIComponent(category)}` : "";
  return clientApi.post<Recommendation>(`/api/users/me/recommendations${query}`);
}
