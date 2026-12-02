import { describe, expect, it, vi } from "vitest";

import { EMPTY_DRAFT } from "./onboardingDraft";
import { savePendingProfile } from "./pendingProfileSave";
import type { SkinProfile } from "./types";

const DRAFT = { ...EMPTY_DRAFT, skinType: "DRY" as const, avoided: [{ id: 1, name: "에탄올" }] };
const api = () => ({
  save: vi.fn(async () => ({}) as SkinProfile),
  addAvoided: vi.fn(async () => undefined),
  removePreference: vi.fn(async () => undefined),
});

describe("savePendingProfile", () => {
  it("보관한 프로필이 없으면 아무것도 하지 않는다", async () => {
    const a = api();
    const store = { read: () => null, clear: vi.fn() };

    await expect(savePendingProfile(store, a)).resolves.toEqual({ status: "none" });
    expect(a.save).not.toHaveBeenCalled();
    expect(store.clear).not.toHaveBeenCalled();
  });

  it("저장하면 기피 성분까지 등록하고 보관한 값을 지운다", async () => {
    const a = api();
    const store = { read: () => DRAFT, clear: vi.fn() };

    await expect(savePendingProfile(store, a)).resolves.toEqual({ status: "saved", failedAvoided: [] });
    expect(a.save).toHaveBeenCalledOnce();
    expect(a.addAvoided).toHaveBeenCalledWith(1);
    expect(store.clear).toHaveBeenCalledOnce();
  });

  it("프로필 저장이 실패하면 보관한 값은 남기고 실패로 알린다 (오류를 던지지 않음)", async () => {
    const a = { ...api(), save: vi.fn(async () => Promise.reject(new Error("offline"))) };
    const store = { read: () => DRAFT, clear: vi.fn() };

    const result = await savePendingProfile(store, a);
    expect(result.status).toBe("failed");
    expect(store.clear).not.toHaveBeenCalled();
  });
});
