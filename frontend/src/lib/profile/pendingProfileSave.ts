import type { AvoidedIngredient, OnboardingDraft } from "./onboardingDraft";
import { saveOnboarding, type SaveOnboardingApi } from "./saveOnboarding";

export type PendingProfileStore = {
  read: () => OnboardingDraft | null;
  clear: () => void;
};

export type PendingSaveResult =
  /** 보관한 프로필이 없음 */
  | { status: "none" }
  /** 저장함. 일부 기피 성분은 등록하지 못했을 수 있다 */
  | { status: "saved"; failedAvoided: AvoidedIngredient[] }
  /** 프로필 저장 실패. 보관한 값은 남겨 두고, 온보딩에서 이어서 저장하게 한다 */
  | { status: "failed"; error: unknown };

/**
 * 가입 직후 비회원 때 입력해 보관한 프로필을 회원 프로필로 저장한다 (FR-PRF-05).
 * 저장에 성공하면 보관한 값을 지운다. 실패하면 남겨 두어 온보딩이 그 값으로 채워 다시 저장할 수 있게 한다.
 * 가입 흐름은 막지 않는다: 오류를 던지지 않고 결과로 알린다.
 */
export async function savePendingProfile(store: PendingProfileStore, api: SaveOnboardingApi): Promise<PendingSaveResult> {
  const draft = store.read();
  if (!draft) return { status: "none" };
  try {
    const { failedAvoided } = await saveOnboarding(draft, api);
    store.clear();
    return { status: "saved", failedAvoided };
  } catch (error) {
    return { status: "failed", error };
  }
}
