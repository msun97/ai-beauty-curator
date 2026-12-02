import { describe, expect, it, vi } from "vitest";

import type { IngredientPreferences } from "@/lib/search/types";

import { listOf, movePreference } from "./preferenceMove";

const item = (ingredientId: number) => ({ ingredientId, standardName: `성분${ingredientId}`, createdAt: "" });
const LISTS: IngredientPreferences = {
  preferred: { limit: 10, items: [item(1)] },
  avoided: { limit: 20, items: [item(2)] },
};

describe("preferenceMove", () => {
  it("성분이 어느 목록에 있는지", () => {
    expect(listOf(LISTS, 1)).toBe("PREFERRED");
    expect(listOf(LISTS, 2)).toBe("AVOIDED");
    expect(listOf(LISTS, 3)).toBeNull();
  });

  it("반대쪽에서 뺀 뒤 등록하고, 등록 결과 목록을 돌려준다", async () => {
    const calls: string[] = [];
    const moved: IngredientPreferences = { preferred: { limit: 10, items: [] }, avoided: { limit: 20, items: [item(2), item(1)] } };
    const api = {
      removePreference: vi.fn(async (id: number) => {
        calls.push(`remove-${id}`);
        return LISTS;
      }),
      addPreference: vi.fn(async (id: number, type: string) => {
        calls.push(`add-${id}-${type}`);
        return moved;
      }),
    };

    await expect(movePreference(api, 1, "AVOIDED")).resolves.toBe(moved);
    expect(calls).toEqual(["remove-1", "add-1-AVOIDED"]);
  });

  it("등록이 실패하면 원래 목록에 다시 등록하고 등록 오류를 던진다", async () => {
    const calls: string[] = [];
    const api = {
      removePreference: vi.fn(async () => LISTS),
      addPreference: vi.fn(async (id: number, type: string) => {
        calls.push(`add-${id}-${type}`);
        if (type === "AVOIDED") throw new Error("PREFERENCE_LIMIT_EXCEEDED");
        return LISTS;
      }),
    };

    await expect(movePreference(api, 1, "AVOIDED")).rejects.toThrow("PREFERENCE_LIMIT_EXCEEDED");
    expect(calls).toEqual(["add-1-AVOIDED", "add-1-PREFERRED"]);
  });

  it("빼기가 실패하면 등록하지 않는다", async () => {
    const api = { removePreference: vi.fn(async () => Promise.reject(new Error("offline"))), addPreference: vi.fn() };

    await expect(movePreference(api, 1, "AVOIDED")).rejects.toThrow("offline");
    expect(api.addPreference).not.toHaveBeenCalled();
  });
});
