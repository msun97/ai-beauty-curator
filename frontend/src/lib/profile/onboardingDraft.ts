import type { SkinProfile, SkinProfileRequest, SkinTypeCode } from "./types";

/**
 * 피부 프로필 온보딩 입력값과 규칙 (FR-PRF-01). 화면과 분리해 단위 테스트한다.
 * 피부 타입만 필수이고 나머지 단계는 건너뛸 수 있다 (30초 안에 입력).
 */

export const ONBOARDING_STEPS = 4;
export type OnboardingStep = 1 | 2 | 3 | 4;

export type AvoidedIngredient = { id: number; name: string };

export type OnboardingDraft = {
  skinType: SkinTypeCode | null;
  sensitive: boolean;
  concerns: string[];
  /** 기피 성분 (표준명). 프로필 저장 후 하나씩 등록한다 */
  avoided: AvoidedIngredient[];
  budgetMin: number | null;
  budgetMax: number | null;
  interestCategories: string[];
};

export const EMPTY_DRAFT: OnboardingDraft = {
  skinType: null,
  sensitive: false,
  concerns: [],
  avoided: [],
  budgetMin: null,
  budgetMax: null,
  interestCategories: [],
};

const SKIN_TYPES: readonly SkinTypeCode[] = ["DRY", "OILY", "COMBINATION", "NORMAL"];

/** ?step= 값. 범위를 벗어나거나 숫자가 아니면 1단계 */
export function parseStep(value: string | null | undefined): OnboardingStep {
  const n = Number(value);
  return Number.isInteger(n) && n >= 1 && n <= ONBOARDING_STEPS ? (n as OnboardingStep) : 1;
}

/** 이 단계에서 "다음"으로 넘어갈 수 있는지. 1단계(피부 타입)만 필수 */
export function canProceed(step: OnboardingStep, draft: OnboardingDraft): boolean {
  return step !== 1 || draft.skinType !== null;
}

/** 아직 입력하지 않은 필수 단계가 있으면 그 단계 (앞 단계를 건너뛰고 주소로 들어온 경우) */
export function firstIncompleteStep(draft: OnboardingDraft): OnboardingStep | null {
  return draft.skinType === null ? 1 : null;
}

export type ToggleResult = { list: string[]; limitReached: boolean };

/** 켜고 끄기. 이미 max개를 골랐으면 더 켜지 않고 limitReached로 알린다 */
export function toggleWithLimit(list: readonly string[], code: string, max: number): ToggleResult {
  if (list.includes(code)) {
    return { list: list.filter((c) => c !== code), limitReached: false };
  }
  if (list.length >= max) {
    return { list: [...list], limitReached: true };
  }
  return { list: [...list, code], limitReached: false };
}

export type AddAvoidedResult = { list: AvoidedIngredient[]; result: "added" | "duplicate" | "limit" };

/** 기피 성분 추가. 같은 성분(별칭으로 찾아도 같은 id)은 한 번만, 최대 개수까지 */
export function addAvoided(list: readonly AvoidedIngredient[], item: AvoidedIngredient, max: number): AddAvoidedResult {
  if (list.some((i) => i.id === item.id)) return { list: [...list], result: "duplicate" };
  if (list.length >= max) return { list: [...list], result: "limit" };
  return { list: [...list, item], result: "added" };
}

/** 저장 실패 시 입력 오류 필드(백엔드 fieldErrors.field)를 고칠 단계 */
const FIELD_STEPS: Record<string, OnboardingStep> = {
  skinType: 1,
  sensitive: 1,
  concerns: 2,
  budgetMin: 4,
  budgetMax: 4,
  interestCategories: 4,
};

export function stepOfField(field: string): OnboardingStep | null {
  return FIELD_STEPS[field.replace(/\[\d+\]$/, "")] ?? null;
}

// --- 예산 -------------------------------------------------------------------

/** 예산 구간. 한 번 눌러 고르게 한다 (슬라이더보다 빠름). 최소 예산은 받지 않는다 */
export const BUDGET_PRESETS = [
  { id: "under10k", label: "1만 원 이하", max: 10_000 },
  { id: "under30k", label: "3만 원 이하", max: 30_000 },
  { id: "under50k", label: "5만 원 이하", max: 50_000 },
  { id: "under100k", label: "10만 원 이하", max: 100_000 },
  { id: "any", label: "상관없어요", max: null },
] as const;

export type BudgetPresetId = (typeof BUDGET_PRESETS)[number]["id"];

/** 지금 예산이 어느 구간인지. 예산을 입력하지 않았으면 "상관없어요", 구간과 다르게 저장된 값(수정 화면 등)이면 null */
export function selectedBudgetPreset(draft: Pick<OnboardingDraft, "budgetMin" | "budgetMax">): BudgetPresetId | null {
  if (draft.budgetMin !== null && draft.budgetMin !== 0) return null;
  return BUDGET_PRESETS.find((p) => p.max === draft.budgetMax)?.id ?? null;
}

export function applyBudgetPreset(draft: OnboardingDraft, id: BudgetPresetId): OnboardingDraft {
  const preset = BUDGET_PRESETS.find((p) => p.id === id);
  return preset ? { ...draft, budgetMin: null, budgetMax: preset.max } : draft;
}

/** 요약에 보여줄 예산 문구 */
export function budgetLabel(draft: Pick<OnboardingDraft, "budgetMin" | "budgetMax">): string {
  const preset = selectedBudgetPreset(draft);
  if (preset) return BUDGET_PRESETS.find((p) => p.id === preset)!.label;
  const won = (n: number) => `${n.toLocaleString("ko-KR")}원`;
  if (draft.budgetMin !== null && draft.budgetMax !== null) return `${won(draft.budgetMin)} ~ ${won(draft.budgetMax)}`;
  if (draft.budgetMin !== null) return `${won(draft.budgetMin)} 이상`;
  return draft.budgetMax !== null ? `${won(draft.budgetMax)} 이하` : "상관없어요";
}

// --- 변환 -------------------------------------------------------------------

/** 저장 요청 본문. 피부 타입을 고르지 않았으면 null (저장할 수 없음) */
export function toRequest(draft: OnboardingDraft): SkinProfileRequest | null {
  if (draft.skinType === null) return null;
  return {
    skinType: draft.skinType,
    sensitive: draft.sensitive,
    concerns: draft.concerns,
    budgetMin: draft.budgetMin,
    budgetMax: draft.budgetMax,
    interestCategories: draft.interestCategories,
  };
}

/** 이미 입력한 프로필로 채운다 (다시 들어온 회원) */
export function fromProfile(profile: SkinProfile, avoided: readonly AvoidedIngredient[]): OnboardingDraft {
  return {
    skinType: profile.skinType.code,
    sensitive: profile.sensitive,
    concerns: profile.concerns.map((c) => c.code),
    avoided: [...avoided],
    budgetMin: profile.budgetMin,
    budgetMax: profile.budgetMax,
    interestCategories: profile.interestCategories.map((c) => c.code),
  };
}

/**
 * 저장소(sessionStorage 등)에서 읽은 값을 검증해 되살린다. 형식이 맞지 않는 항목은 버린다.
 * 다른 버전의 화면이 저장한 값이나 사용자가 고친 값이 들어와도 화면이 깨지지 않게 한다.
 */
export function parseDraft(raw: string | null): OnboardingDraft | null {
  if (!raw) return null;
  let value: unknown;
  try {
    value = JSON.parse(raw);
  } catch {
    return null;
  }
  if (typeof value !== "object" || value === null) return null;
  const v = value as Record<string, unknown>;
  const strings = (x: unknown) =>
    Array.isArray(x) ? [...new Set(x.filter((s): s is string => typeof s === "string" && s !== ""))] : [];
  const amount = (x: unknown) => (typeof x === "number" && Number.isInteger(x) && x >= 0 ? x : null);
  const avoided = Array.isArray(v.avoided)
    ? v.avoided.filter(
        (i): i is AvoidedIngredient =>
          typeof i === "object" &&
          i !== null &&
          Number.isInteger((i as AvoidedIngredient).id) &&
          typeof (i as AvoidedIngredient).name === "string",
      )
    : [];
  return {
    skinType: SKIN_TYPES.includes(v.skinType as SkinTypeCode) ? (v.skinType as SkinTypeCode) : null,
    sensitive: v.sensitive === true,
    concerns: strings(v.concerns),
    avoided: avoided.filter((item, index) => avoided.findIndex((i) => i.id === item.id) === index),
    budgetMin: amount(v.budgetMin),
    budgetMax: amount(v.budgetMax),
    interestCategories: strings(v.interestCategories),
  };
}
