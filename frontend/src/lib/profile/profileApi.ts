import "client-only";

import { ApiError, clientApi } from "@/lib/api/client";
import type { IngredientPreferences, PreferenceType } from "@/lib/search/types";

import { SKIN_PROFILE_NOT_FOUND, type SkinProfile, type SkinProfileOptions, type SkinProfileRequest } from "./types";

const PROFILE_PATH = "/api/users/me/skin-profile";
const PREFERENCES_PATH = "/api/users/me/ingredient-preferences";

/** 브라우저에서 부르는 피부 프로필 API (FR-PRF-01~04) */
export const profileApi = {
  /** 입력 선택지 (비회원도 조회) */
  options: () => clientApi.get<SkinProfileOptions>("/api/skin-profile/options"),

  /** 내 프로필. 아직 입력하지 않았으면 null */
  get: async (): Promise<SkinProfile | null> => {
    try {
      return await clientApi.get<SkinProfile>(PROFILE_PATH);
    } catch (e) {
      if (e instanceof ApiError && e.code === SKIN_PROFILE_NOT_FOUND) {
        return null;
      }
      throw e;
    }
  },

  /** 저장·수정 (전체 교체). 저장된 프로필을 돌려준다 */
  save: (request: SkinProfileRequest) => clientApi.put<SkinProfile>(PROFILE_PATH, request),

  /** 내 선호·기피 성분 */
  preferences: () => clientApi.get<IngredientPreferences>(PREFERENCES_PATH),

  /**
   * 선호·기피 성분 등록. 바뀐 목록을 돌려준다.
   * 같은 목록에 이미 있으면 그대로, 반대쪽 목록에 있으면 409 PREFERENCE_CONFLICT, 최대 개수면 PREFERENCE_LIMIT_EXCEEDED
   */
  addPreference: (ingredientId: number, type: PreferenceType) =>
    clientApi.put<IngredientPreferences>(`${PREFERENCES_PATH}/${ingredientId}`, { type }),

  /** 기피 성분 등록 (addPreference의 기피 전용) */
  addAvoided: (ingredientId: number) => profileApi.addPreference(ingredientId, "AVOIDED"),

  /** 선호·기피 목록에서 빼기. 바뀐 목록을 돌려준다. 없는 성분이어도 결과는 같다 */
  removePreference: (ingredientId: number) =>
    clientApi.delete<IngredientPreferences>(`${PREFERENCES_PATH}/${ingredientId}`),
};
