import { fromProfile, toRequest, type OnboardingDraft } from "./onboardingDraft";
import type { SkinProfile, SkinProfileRequest } from "./types";

/**
 * 프로필 수정 화면 (FR-PRF-04). 기피·선호 성분은 별도 관리 화면에서 다루므로 여기서는 비교·저장하지 않는다.
 */

/** 저장된 프로필로 수정 화면 입력값을 만든다 */
export function editDraftOf(profile: SkinProfile): OnboardingDraft {
  return fromProfile(profile, []);
}

/** 저장된 프로필과 비교해 바뀐 게 있는지. 목록은 순서와 관계없이 같은 항목이면 같다고 본다 */
export function isDirty(profile: SkinProfile, draft: OnboardingDraft): boolean {
  const before = toRequest(editDraftOf(profile));
  const after = toRequest(draft);
  if (!before || !after) return true;
  return !sameRequest(before, after);
}

function sameRequest(a: SkinProfileRequest, b: SkinProfileRequest): boolean {
  return (
    a.skinType === b.skinType &&
    a.sensitive === b.sensitive &&
    a.budgetMin === b.budgetMin &&
    a.budgetMax === b.budgetMax &&
    sameSet(a.concerns, b.concerns) &&
    sameSet(a.interestCategories, b.interestCategories)
  );
}

function sameSet(a: readonly string[], b: readonly string[]): boolean {
  return a.length === b.length && a.every((v) => b.includes(v));
}

/** 수정 화면의 섹션. 저장 실패 시 입력 오류 필드(백엔드 fieldErrors.field)가 속한 섹션에 문구를 붙인다 */
export type EditSection = "skin-type" | "concerns" | "budget" | "categories";

const FIELD_SECTIONS: Record<string, EditSection> = {
  skinType: "skin-type",
  sensitive: "skin-type",
  concerns: "concerns",
  budgetMin: "budget",
  budgetMax: "budget",
  interestCategories: "categories",
};

export function sectionOfField(field: string): EditSection | null {
  return FIELD_SECTIONS[field.replace(/\[\d+\]$/, "")] ?? null;
}
