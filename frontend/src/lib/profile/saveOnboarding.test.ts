import { describe, expect, it, vi } from "vitest";

import { EMPTY_DRAFT, type OnboardingDraft } from "./onboardingDraft";
import { saveOnboarding } from "./saveOnboarding";
import type { SkinProfile } from "./types";

const PROFILE = { skinType: { code: "DRY", name: "건성" } } as SkinProfile;
const DRAFT: OnboardingDraft = {
  ...EMPTY_DRAFT,
  skinType: "DRY",
  avoided: [
    { id: 1, name: "에탄올" },
    { id: 2, name: "리모넨" },
    { id: 3, name: "향료" },
  ],
};

describe("saveOnboarding", () => {
  it("프로필을 저장한 뒤 기피 성분을 순서대로 등록한다 (이미 등록된 것은 건너뜀)", async () => {
    const calls: string[] = [];
    const api = {
      save: vi.fn(async () => {
        calls.push("save");
        return PROFILE;
      }),
      addAvoided: vi.fn(async (id: number) => {
        calls.push(`avoid-${id}`);
      }),
      removePreference: vi.fn(async (id: number) => {
        calls.push(`remove-${id}`);
      }),
    };

    // 원래 2, 9가 기피 성분이었고 온보딩에서 9를 뺐다
    const result = await saveOnboarding(DRAFT, api, [2, 9]);

    expect(calls).toEqual(["save", "avoid-1", "avoid-3", "remove-9"]);
    expect(result).toEqual({ profile: PROFILE, failedAvoided: [], failedRemovals: [] });
  });

  it("기피 성분 일부가 실패해도 나머지는 등록하고, 실패한 성분만 알려준다", async () => {
    const api = {
      save: vi.fn(async () => PROFILE),
      addAvoided: vi.fn(async (id: number) => {
        if (id === 2) throw new Error("PREFERENCE_CONFLICT");
      }),
      removePreference: vi.fn(async () => Promise.reject(new Error("boom"))),
    };

    const result = await saveOnboarding(DRAFT, api, [7]);

    expect(api.addAvoided).toHaveBeenCalledTimes(3);
    expect(result.failedAvoided).toEqual([{ id: 2, name: "리모넨" }]);
    expect(result.failedRemovals).toEqual([7]);
  });

  it("프로필 저장이 실패하면 기피 성분은 등록하지 않고 오류를 던진다", async () => {
    const api = { save: vi.fn(async () => Promise.reject(new Error("boom"))), addAvoided: vi.fn(), removePreference: vi.fn() };

    await expect(saveOnboarding(DRAFT, api)).rejects.toThrow("boom");
    expect(api.addAvoided).not.toHaveBeenCalled();
  });

  it("피부 타입이 없으면 요청을 보내지 않는다", async () => {
    const api = { save: vi.fn(), addAvoided: vi.fn(), removePreference: vi.fn() };

    await expect(saveOnboarding(EMPTY_DRAFT, api)).rejects.toThrow();
    expect(api.save).not.toHaveBeenCalled();
  });
});
