/** 피부 프로필 온보딩 화면. 비회원도 들어올 수 있어 PROTECTED_PATHS에 넣지 않는다 (FR-PRF-05) */
export const ONBOARDING_PATH = "/onboarding/skin-profile";

/** 피부 프로필 수정 화면 (로그인 필요) */
export const EDIT_PATH = "/my/skin-profile";

/** 선호·기피 성분 관리 화면 (로그인 필요). ?tab=avoided|preferred */
export const INGREDIENTS_PATH = "/my/ingredients";

export type IngredientTab = "avoided" | "preferred";

/** ?tab= 값. 모르는 값이면 기피 성분 탭 */
export function parseIngredientTab(value: string | string[] | undefined): IngredientTab {
  return value === "preferred" ? "preferred" : "avoided";
}

export function ingredientsPath(tab: IngredientTab): string {
  return tab === "avoided" ? INGREDIENTS_PATH : `${INGREDIENTS_PATH}?tab=${tab}`;
}
