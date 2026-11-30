import "server-only";

import { serverApi } from "@/lib/api/server";

import type { IngredientPreferences } from "./types";

/**
 * 내 선호·기피 성분 (검색 성분 탭·상품 상세·성분 상세의 강조용). 비회원·로그인 만료면 null.
 * 브라우저에서 부르면 비회원의 401이 "로그인 만료" 처리(로그인 화면으로 이동)로 이어지므로 서버에서 미리 불러온다.
 */
export async function loadMyPreferences(): Promise<IngredientPreferences | null> {
  try {
    return await serverApi.get<IngredientPreferences>("/api/users/me/ingredient-preferences");
  } catch {
    return null;
  }
}
