import { toRequest, type AvoidedIngredient, type OnboardingDraft } from "./onboardingDraft";
import type { SkinProfile, SkinProfileRequest } from "./types";

export type SaveOnboardingApi = {
  save: (request: SkinProfileRequest) => Promise<SkinProfile>;
  addAvoided: (ingredientId: number) => Promise<unknown>;
  removePreference: (ingredientId: number) => Promise<unknown>;
};

export type SaveOnboardingResult = {
  profile: SkinProfile;
  /** 등록하지 못한 기피 성분 (반대쪽 목록에 이미 있음, 개수 초과, 일시 오류 등). 프로필은 저장됐다 */
  failedAvoided: AvoidedIngredient[];
  /** 빼지 못한 기존 기피 성분 id */
  failedRemovals: number[];
};

/**
 * 온보딩 입력을 저장한다 (FR-PRF-01, 02).
 * 1) 프로필을 먼저 저장한다. 실패하면 그 오류를 그대로 던진다 (기피 성분도 등록하지 않음).
 * 2) 기피 성분 목록을 입력과 맞춘다: 새로 추가한 성분은 등록하고, 원래 있던 성분(alreadyAvoided) 중
 *    온보딩에서 뺀 성분은 지운다. 일부가 실패해도 프로필 저장은 되돌리지 않고 실패한 것만 알려준다.
 */
export async function saveOnboarding(
  draft: OnboardingDraft,
  api: SaveOnboardingApi,
  alreadyAvoided: readonly number[] = [],
): Promise<SaveOnboardingResult> {
  const request = toRequest(draft);
  if (!request) {
    throw new Error("피부 타입을 고르지 않아 저장할 수 없습니다.");
  }
  const profile = await api.save(request);

  const failedAvoided: AvoidedIngredient[] = [];
  // 백엔드가 회원 단위로 잠그고 개수를 세므로 동시에 보내지 않고 순서대로 등록한다
  for (const item of draft.avoided) {
    if (alreadyAvoided.includes(item.id)) continue;
    try {
      await api.addAvoided(item.id);
    } catch {
      failedAvoided.push(item);
    }
  }
  const failedRemovals: number[] = [];
  const kept = new Set(draft.avoided.map((i) => i.id));
  for (const id of alreadyAvoided) {
    if (kept.has(id)) continue;
    try {
      await api.removePreference(id);
    } catch {
      failedRemovals.push(id);
    }
  }
  return { profile, failedAvoided, failedRemovals };
}
