import type { IngredientPreferences, PreferenceType } from "./types";

export const PREFERENCE_LABEL: Record<PreferenceType, string> = { PREFERRED: "선호 성분", AVOIDED: "기피 성분" };

/** 이 성분이 내 선호·기피 목록 중 어디에 있는지. 비회원이거나 없으면 null */
export function preferenceOf(preferences: IngredientPreferences | null, ingredientId: number): PreferenceType | null {
  if (!preferences) return null;
  if (preferences.avoided.items.some((i) => i.ingredientId === ingredientId)) return "AVOIDED";
  if (preferences.preferred.items.some((i) => i.ingredientId === ingredientId)) return "PREFERRED";
  return null;
}

/** 등록 성공 안내 문구 (검색 성분 탭·성분 상세 공용) */
export function preferenceAddedMessage(name: string, type: PreferenceType): string {
  return type === "AVOIDED"
    ? `${name}을(를) 기피 성분에 추가했어요. 이 성분이 든 제품은 추천에서 빠져요.`
    : `${name}을(를) 선호 성분에 추가했어요.`;
}
