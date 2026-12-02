import { describe, expect, it } from "vitest";

import {
  EMPTY_DRAFT,
  addAvoided,
  applyBudgetPreset,
  budgetLabel,
  canProceed,
  firstIncompleteStep,
  fromProfile,
  parseDraft,
  parseStep,
  selectedBudgetPreset,
  stepOfField,
  toRequest,
  toggleWithLimit,
  type OnboardingDraft,
} from "./onboardingDraft";
import type { SkinProfile } from "./types";

const DRAFT: OnboardingDraft = {
  skinType: "DRY",
  sensitive: true,
  concerns: ["DRYNESS", "REDNESS"],
  avoided: [{ id: 3, name: "에탄올" }],
  budgetMin: null,
  budgetMax: 30_000,
  interestCategories: ["CREAM"],
};

describe("onboardingDraft", () => {
  it("?step= 값은 1~4만 받고 나머지는 1단계", () => {
    expect(parseStep("3")).toBe(3);
    expect(["0", "5", "2.5", "abc", "", null, undefined].map(parseStep)).toEqual([1, 1, 1, 1, 1, 1, 1]);
  });

  it("피부 타입만 필수: 1단계는 타입을 골라야 넘어가고, 나머지 단계는 비워도 넘어간다", () => {
    expect(canProceed(1, EMPTY_DRAFT)).toBe(false);
    expect(canProceed(1, { ...EMPTY_DRAFT, skinType: "OILY" })).toBe(true);
    expect([2, 3, 4].every((s) => canProceed(s as 2 | 3 | 4, EMPTY_DRAFT))).toBe(true);
    expect(firstIncompleteStep(EMPTY_DRAFT)).toBe(1);
    expect(firstIncompleteStep(DRAFT)).toBeNull();
  });

  it("고민은 최대 개수까지만 켜지고, 넘으면 limitReached. 켠 것을 다시 누르면 끈다", () => {
    expect(toggleWithLimit(["A", "B"], "C", 3)).toEqual({ list: ["A", "B", "C"], limitReached: false });
    expect(toggleWithLimit(["A", "B", "C"], "D", 3)).toEqual({ list: ["A", "B", "C"], limitReached: true });
    expect(toggleWithLimit(["A", "B", "C"], "B", 3)).toEqual({ list: ["A", "C"], limitReached: false });
  });

  it("기피 성분은 같은 성분을 한 번만, 최대 개수까지 추가한다", () => {
    const list = [{ id: 1, name: "에탄올" }];
    expect(addAvoided(list, { id: 2, name: "리모넨" }, 20)).toEqual({
      list: [...list, { id: 2, name: "리모넨" }],
      result: "added",
    });
    expect(addAvoided(list, { id: 1, name: "에탄올" }, 20).result).toBe("duplicate");
    expect(addAvoided(list, { id: 2, name: "리모넨" }, 1).result).toBe("limit");
  });

  it("예산 구간: 고르면 최대 예산만 정하고, 저장된 값으로 어느 구간인지 찾는다", () => {
    const picked = applyBudgetPreset({ ...EMPTY_DRAFT, budgetMin: 5_000 }, "under50k");
    expect([picked.budgetMin, picked.budgetMax]).toEqual([null, 50_000]);
    expect(selectedBudgetPreset(picked)).toBe("under50k");
    expect(selectedBudgetPreset(applyBudgetPreset(DRAFT, "any"))).toBe("any");
    expect(selectedBudgetPreset({ budgetMin: 0, budgetMax: 10_000 })).toBe("under10k");
    // 구간과 다르게 저장된 값은 어느 구간도 아니다
    expect(selectedBudgetPreset({ budgetMin: 10_000, budgetMax: 30_000 })).toBeNull();
    expect(selectedBudgetPreset({ budgetMin: null, budgetMax: 20_000 })).toBeNull();
  });

  it("예산 문구", () => {
    expect(budgetLabel({ budgetMin: null, budgetMax: 30_000 })).toBe("3만 원 이하");
    expect(budgetLabel({ budgetMin: null, budgetMax: null })).toBe("상관없어요");
    expect(budgetLabel({ budgetMin: 10_000, budgetMax: 30_000 })).toBe("10,000원 ~ 30,000원");
    expect(budgetLabel({ budgetMin: null, budgetMax: 25_000 })).toBe("25,000원 이하");
    expect(budgetLabel({ budgetMin: 10_000, budgetMax: null })).toBe("10,000원 이상");
  });

  it("입력 오류 필드를 고칠 단계 (목록 항목 표기 concerns[0]도)", () => {
    expect(stepOfField("skinType")).toBe(1);
    expect(stepOfField("concerns[1]")).toBe(2);
    expect(stepOfField("budgetMax")).toBe(4);
    expect(stepOfField("unknown")).toBeNull();
  });

  it("저장 요청 본문: 기피 성분은 빼고(따로 등록), 피부 타입이 없으면 null", () => {
    expect(toRequest(DRAFT)).toEqual({
      skinType: "DRY",
      sensitive: true,
      concerns: ["DRYNESS", "REDNESS"],
      budgetMin: null,
      budgetMax: 30_000,
      interestCategories: ["CREAM"],
    });
    expect(toRequest(EMPTY_DRAFT)).toBeNull();
  });

  it("저장된 프로필로 채운다", () => {
    const profile: SkinProfile = {
      skinType: { code: "DRY", name: "건성" },
      sensitive: true,
      concerns: [
        { code: "DRYNESS", name: "건조" },
        { code: "REDNESS", name: "붉은기" },
      ],
      budgetMin: null,
      budgetMax: 30_000,
      interestCategories: [{ code: "CREAM", name: "크림" }],
      updatedAt: "2026-12-01T00:00:00Z",
    };
    expect(fromProfile(profile, [{ id: 3, name: "에탄올" }])).toEqual(DRAFT);
  });

  it("저장소 값은 검증해서 되살리고, 형식이 틀린 항목은 버린다", () => {
    expect(parseDraft(JSON.stringify(DRAFT))).toEqual(DRAFT);
    expect(parseDraft(null)).toBeNull();
    expect(parseDraft("not json")).toBeNull();
    expect(parseDraft("42")).toBeNull();
    expect(
      parseDraft(
        JSON.stringify({
          skinType: "SUPER_DRY",
          sensitive: "yes",
          concerns: ["A", "A", 3, ""],
          avoided: [{ id: 1, name: "x" }, { id: 1, name: "x" }, { id: "2", name: "y" }, null],
          budgetMin: -1,
          budgetMax: 1.5,
          interestCategories: "CREAM",
        }),
      ),
    ).toEqual({
      skinType: null,
      sensitive: false,
      concerns: ["A"],
      avoided: [{ id: 1, name: "x" }],
      budgetMin: null,
      budgetMax: null,
      interestCategories: [],
    });
  });
});
