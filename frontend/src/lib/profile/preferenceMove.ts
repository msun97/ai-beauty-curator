import type { IngredientPreferences, PreferenceType } from "@/lib/search/types";

export type PreferenceApi = {
  addPreference: (ingredientId: number, type: PreferenceType) => Promise<IngredientPreferences>;
  removePreference: (ingredientId: number) => Promise<IngredientPreferences>;
};

export const OPPOSITE: Record<PreferenceType, PreferenceType> = { PREFERRED: "AVOIDED", AVOIDED: "PREFERRED" };

/** 이 성분이 어느 목록에 있는지. 없으면 null */
export function listOf(preferences: IngredientPreferences, ingredientId: number): PreferenceType | null {
  if (preferences.preferred.items.some((i) => i.ingredientId === ingredientId)) return "PREFERRED";
  if (preferences.avoided.items.some((i) => i.ingredientId === ingredientId)) return "AVOIDED";
  return null;
}

/**
 * 반대쪽 목록에 있는 성분을 to 목록으로 옮긴다 (같은 성분을 선호·기피에 동시에 둘 수 없음 - FR-PRF-03).
 * 백엔드에 옮기기 API가 없어 반대쪽에서 뺀 뒤 등록한다. 등록이 실패하면(개수 초과 등) 원래 목록에 다시 등록해
 * 되돌리고 등록 오류를 던진다. 되돌리기까지 실패하면 성분이 양쪽 모두에서 빠질 수 있다 (다시 추가하면 됨).
 *
 * @returns 옮긴 뒤의 목록
 */
export async function movePreference(
  api: PreferenceApi,
  ingredientId: number,
  to: PreferenceType,
): Promise<IngredientPreferences> {
  await api.removePreference(ingredientId);
  try {
    return await api.addPreference(ingredientId, to);
  } catch (error) {
    try {
      await api.addPreference(ingredientId, OPPOSITE[to]);
    } catch {
      // 되돌리기도 실패: 원래 오류를 알리는 것이 우선이다
    }
    throw error;
  }
}
