import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  addGuestCompare,
  clearGuestCompare,
  GUEST_COMPARE_KEY,
  isMixedCategory,
  readGuestCompare,
  removeGuestCompare,
  subscribeGuestCompare,
} from "./guestCompare";

/** 테스트 환경(node)에는 window가 없어 localStorage와 이벤트만 흉내 낸다 */
function fakeWindow(storage: Map<string, string>, options: { broken?: boolean } = {}) {
  const target = new EventTarget();
  const guard = () => {
    if (options.broken) throw new Error("SecurityError");
  };
  return Object.assign(target, {
    localStorage: {
      getItem: (key: string) => {
        guard();
        return storage.get(key) ?? null;
      },
      setItem: (key: string, value: string) => {
        guard();
        storage.set(key, value);
      },
      removeItem: (key: string) => {
        guard();
        storage.delete(key);
      },
    },
  });
}

const cream = (productId: number) => ({ productId, categoryCode: "CREAM" });

describe("비회원 비교 목록 (FR-CMP-01)", () => {
  let storage: Map<string, string>;

  beforeEach(() => {
    storage = new Map();
    vi.stubGlobal("window", fakeWindow(storage));
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("담은 순서대로 쌓는다", () => {
    expect(addGuestCompare(cream(3))).toEqual({ status: "added", count: 1, mixedCategory: false });
    expect(addGuestCompare(cream(1))).toEqual({ status: "added", count: 2, mixedCategory: false });
    expect(readGuestCompare().map((i) => i.productId)).toEqual([3, 1]);
  });

  it("이미 담은 상품은 그대로 두고 exists", () => {
    addGuestCompare(cream(1));
    addGuestCompare(cream(2));
    expect(addGuestCompare(cream(1))).toEqual({ status: "exists", count: 2, mixedCategory: false });
    expect(readGuestCompare().map((i) => i.productId)).toEqual([1, 2]);
  });

  it("3개가 차면 더 담지 않는다", () => {
    [1, 2, 3].forEach((id) => addGuestCompare(cream(id)));
    expect(addGuestCompare(cream(4))).toEqual({ status: "full" });
    expect(readGuestCompare()).toHaveLength(3);
  });

  it("가득 차도 이미 담은 상품이면 exists", () => {
    [1, 2, 3].forEach((id) => addGuestCompare(cream(id)));
    expect(addGuestCompare(cream(2)).status).toBe("exists");
  });

  it("카테고리가 다른 상품을 담으면 mixedCategory", () => {
    addGuestCompare(cream(1));
    expect(addGuestCompare({ productId: 2, categoryCode: "TONER" })).toEqual({
      status: "added",
      count: 2,
      mixedCategory: true,
    });
  });

  it("빼기와 비우기. 다 빼면 저장소에서 지운다", () => {
    [1, 2, 3].forEach((id) => addGuestCompare(cream(id)));
    removeGuestCompare([1, 3]);
    expect(readGuestCompare().map((i) => i.productId)).toEqual([2]);
    clearGuestCompare();
    expect(readGuestCompare()).toEqual([]);
    expect(storage.has(GUEST_COMPARE_KEY)).toBe(false);
  });

  it("없는 상품을 빼면 알리지 않는다", () => {
    addGuestCompare(cream(1));
    const listener = vi.fn();
    subscribeGuestCompare(listener);
    removeGuestCompare([9]);
    expect(listener).not.toHaveBeenCalled();
  });

  it("내용이 같으면 같은 배열을 돌려준다 (화면이 불필요하게 다시 그려지지 않게)", () => {
    addGuestCompare(cream(1));
    expect(readGuestCompare()).toBe(readGuestCompare());
  });

  it("바뀌면 구독자에게 알린다", () => {
    const listener = vi.fn();
    const unsubscribe = subscribeGuestCompare(listener);
    addGuestCompare(cream(1));
    expect(listener).toHaveBeenCalledTimes(1);
    unsubscribe();
    addGuestCompare(cream(2));
    expect(listener).toHaveBeenCalledTimes(1);
  });

  it("저장된 값이 깨져 있으면 빈 목록, 잘못된·중복 항목은 버리고 3개까지만 읽는다", () => {
    storage.set(GUEST_COMPARE_KEY, "{not json");
    expect(readGuestCompare()).toEqual([]);
    storage.set(
      GUEST_COMPARE_KEY,
      JSON.stringify([cream(1), { productId: "2", categoryCode: "CREAM" }, null, cream(1), cream(-3), cream(4), cream(5), cream(6)]),
    );
    expect(readGuestCompare().map((i) => i.productId)).toEqual([1, 4, 5]);
  });

  it("저장소를 쓸 수 없는 환경에서도 오류 없이 빈 목록", () => {
    vi.stubGlobal("window", fakeWindow(storage, { broken: true }));
    expect(() => addGuestCompare(cream(1))).not.toThrow();
    expect(readGuestCompare()).toEqual([]);
  });

  it("카테고리 섞임 판단", () => {
    expect(isMixedCategory([])).toBe(false);
    expect(isMixedCategory(["CREAM", "CREAM"])).toBe(false);
    expect(isMixedCategory(["CREAM", "TONER"])).toBe(true);
  });
});
