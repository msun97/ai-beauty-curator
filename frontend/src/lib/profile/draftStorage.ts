import { parseDraft, type OnboardingDraft } from "./onboardingDraft";

/**
 * 입력 중인 온보딩 값. 새로고침하거나 단계를 오가도 사라지지 않게 이 탭(sessionStorage)에만 둔다.
 * 저장소를 쓸 수 없는 환경(사생활 보호 모드 등)에서도 화면은 계속 동작하게 모든 접근을 try로 감싼다.
 */
export const ONBOARDING_DRAFT_KEY = "pickly:onboarding-draft";

export function readOnboardingDraft(): OnboardingDraft | null {
  try {
    return parseDraft(window.sessionStorage.getItem(ONBOARDING_DRAFT_KEY));
  } catch {
    return null;
  }
}

export function writeOnboardingDraft(draft: OnboardingDraft) {
  try {
    window.sessionStorage.setItem(ONBOARDING_DRAFT_KEY, JSON.stringify(draft));
  } catch {
    // 저장할 수 없으면 이 화면 안에서만 유지한다
  }
}

export function clearOnboardingDraft() {
  try {
    window.sessionStorage.removeItem(ONBOARDING_DRAFT_KEY);
  } catch {
    // 무시
  }
}
