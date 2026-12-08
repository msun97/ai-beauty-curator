import "server-only";

import { ApiError } from "@/lib/api/errors";
import { serverApi } from "@/lib/api/server";

import type { IngredientPreferences, PreferenceState } from "./types";

/**
 * 내 선호·기피 성분 (검색 성분 탭·트렌드 성분 탭·성분 상세). 서버에서 미리 불러온다:
 * 브라우저에서 부르면 비회원의 401이 "로그인 만료" 처리(로그인 화면으로 이동)로 이어진다.
 */
export type { PreferenceState };

export async function loadPreferenceState(): Promise<PreferenceState> {
  try {
    return { kind: "member", preferences: await serverApi.get<IngredientPreferences>("/api/users/me/ingredient-preferences") };
  } catch (e) {
    return e instanceof ApiError && e.status === 401 ? { kind: "guest" } : { kind: "unavailable" };
  }
}

/** 강조 표시에만 쓸 때 (상품 상세 전성분). 못 불러오면 강조 없이 보여 준다 */
export async function loadMyPreferences(): Promise<IngredientPreferences | null> {
  const state = await loadPreferenceState();
  return state.kind === "member" ? state.preferences : null;
}
