import { describe, expect, it, vi } from "vitest";

import { mergeGuestCompare } from "./guestMerge";
import type { CompareMergeResult } from "./types";

const list = { items: [], mixedCategory: false, maxItems: 3 };
const items = [
  { productId: 5, categoryCode: "CREAM" },
  { productId: 2, categoryCode: "CREAM" },
];

describe("로그인 직후 비회원 비교 목록 옮기기 (FR-CMP-01)", () => {
  it("옮길 목록이 없으면 부르지 않는다", async () => {
    const merge = vi.fn();
    expect(await mergeGuestCompare({ read: () => [], clear: vi.fn(), merge })).toEqual({ status: "none" });
    expect(merge).not.toHaveBeenCalled();
  });

  it("담은 순서대로 보내고, 옮기면 브라우저 목록을 비우고 못 담은 수를 알려준다", async () => {
    const clear = vi.fn();
    const merge = vi.fn(async (): Promise<CompareMergeResult> => ({ list, notAdded: [2] }));
    expect(await mergeGuestCompare({ read: () => items, clear, merge })).toEqual({ status: "merged", notAdded: 1 });
    expect(merge).toHaveBeenCalledWith([5, 2]);
    expect(clear).toHaveBeenCalled();
  });

  it("실패하면 브라우저 목록을 남긴다", async () => {
    const clear = vi.fn();
    const merge = vi.fn(async () => {
      throw new Error("network");
    });
    expect(await mergeGuestCompare({ read: () => items, clear, merge })).toEqual({ status: "failed" });
    expect(clear).not.toHaveBeenCalled();
  });
});
