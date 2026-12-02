/** 피부 타입 코드 (백엔드 SkinType과 같아야 한다) */
export type SkinTypeCode = "DRY" | "OILY" | "COMBINATION" | "NORMAL";

/** ResSkinProfileOptionsDTO: 프로필 입력 선택지 (로그인 없이 조회) */
export type SkinProfileOptions = {
  skinTypes: { code: SkinTypeCode; name: string; description: string }[];
  sensitivity: { description: string };
  concerns: { code: string; name: string; description: string }[];
  categories: { code: string; name: string }[];
  limits: {
    maxConcerns: number;
    maxAvoidedIngredients: number;
    maxPreferredIngredients: number;
    maxBudget: number;
  };
};

type CodeName = { code: string; name: string };

/** ResSkinProfileDTO. 예산은 입력하지 않았으면 null */
export type SkinProfile = {
  skinType: CodeName & { code: SkinTypeCode };
  sensitive: boolean;
  concerns: CodeName[];
  budgetMin: number | null;
  budgetMax: number | null;
  interestCategories: CodeName[];
  updatedAt: string;
};

/** ReqSkinProfileDTO. 전체 교체라 보내지 않은 목록은 비워진다 */
export type SkinProfileRequest = {
  skinType: SkinTypeCode;
  sensitive: boolean;
  concerns: string[];
  budgetMin: number | null;
  budgetMax: number | null;
  interestCategories: string[];
};

/** 프로필을 아직 입력하지 않았을 때 GET 응답 코드 (404) */
export const SKIN_PROFILE_NOT_FOUND = "SKIN_PROFILE_NOT_FOUND";
