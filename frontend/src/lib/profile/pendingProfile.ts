import { parseDraft, type OnboardingDraft } from "./onboardingDraft";

/**
 * 비회원이 온보딩을 마치고 가입하러 갈 때 보관하는 프로필 (FR-PRF-05).
 * 서버로 보내지 않고 이 기기의 브라우저(localStorage)에만 두며, 가입을 마치면 회원 프로필로 저장하고 지운다.
 * 이메일 인증 메일을 확인하느라 탭을 바꿔도 이어지게 sessionStorage가 아닌 localStorage를 쓰고,
 * 피부 정보를 오래 남기지 않도록 보관 기간(1일)이 지나면 버린다.
 */
export const PENDING_PROFILE_KEY = "pickly:pending-skin-profile";
export const PENDING_PROFILE_TTL_MS = 24 * 60 * 60 * 1000;

type Stored = { savedAt: number; draft: unknown };

export function writePendingProfile(draft: OnboardingDraft, now = Date.now()) {
  try {
    window.localStorage.setItem(PENDING_PROFILE_KEY, JSON.stringify({ savedAt: now, draft } satisfies Stored));
  } catch {
    // 저장할 수 없으면 가입 후 다시 입력한다
  }
}

/** 보관 중인 프로필. 없거나 형식이 틀렸거나 보관 기간이 지났으면 null (지난 것은 지운다) */
export function readPendingProfile(now = Date.now()): OnboardingDraft | null {
  let raw: string | null;
  try {
    raw = window.localStorage.getItem(PENDING_PROFILE_KEY);
  } catch {
    return null;
  }
  const result = parsePendingProfile(raw, now);
  if (raw !== null && result === null) clearPendingProfile();
  return result;
}

export function clearPendingProfile() {
  try {
    window.localStorage.removeItem(PENDING_PROFILE_KEY);
  } catch {
    // 무시
  }
}

export function parsePendingProfile(raw: string | null, now: number): OnboardingDraft | null {
  if (!raw) return null;
  let value: Partial<Stored>;
  try {
    value = JSON.parse(raw) as Partial<Stored>;
  } catch {
    return null;
  }
  if (typeof value?.savedAt !== "number" || now - value.savedAt > PENDING_PROFILE_TTL_MS || now < value.savedAt) {
    return null;
  }
  const draft = parseDraft(JSON.stringify(value.draft ?? null));
  // 피부 타입이 없으면 저장할 수 없는 값이다
  return draft && draft.skinType ? draft : null;
}
