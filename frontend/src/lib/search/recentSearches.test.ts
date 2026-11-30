import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  addRecentSearch,
  clearRecentSearches,
  readRecentSearches,
  RECENT_SEARCHES_KEY,
  RECENT_SEARCHES_MAX,
  removeRecentSearch,
  subscribeRecentSearches,
} from "./recentSearches";

/** 테스트 환경(node)에는 window가 없어 localStorage와 이벤트만 흉내 낸다 */
function fakeWindow(storage: Map<string, string>, options: { broken?: boolean } = {}) {
  const target = new EventTarget();
  return Object.assign(target, {
    localStorage: {
      getItem: (key: string) => {
        if (options.broken) throw new Error("SecurityError");
        return storage.get(key) ?? null;
      },
      setItem: (key: string, value: string) => {
        if (options.broken) throw new Error("QuotaExceededError");
        storage.set(key, value);
      },
    },
  });
}

describe("최근 검색어 (FR-SRC-04)", () => {
  let storage: Map<string, string>;

  beforeEach(() => {
    storage = new Map();
    vi.stubGlobal("window", fakeWindow(storage));
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("최근 것이 먼저, 앞뒤 공백은 지우고 빈 검색어는 저장하지 않는다", () => {
    addRecentSearch("토너");
    addRecentSearch("  세라마이드 ");
    addRecentSearch("   ");
    expect(readRecentSearches()).toEqual(["세라마이드", "토너"]);
  });

  it("이미 있는 검색어(대소문자 무시)는 맨 앞으로 옮긴다", () => {
    addRecentSearch("Niacinamide");
    addRecentSearch("토너");
    addRecentSearch("niacinamide");
    expect(readRecentSearches()).toEqual(["niacinamide", "토너"]);
  });

  it(`최대 ${RECENT_SEARCHES_MAX}개까지, 넘으면 오래된 것부터 뺀다`, () => {
    for (let i = 1; i <= RECENT_SEARCHES_MAX + 2; i++) addRecentSearch(`검색어${i}`);
    const list = readRecentSearches();
    expect(list).toHaveLength(RECENT_SEARCHES_MAX);
    expect(list[0]).toBe(`검색어${RECENT_SEARCHES_MAX + 2}`);
    expect(list).not.toContain("검색어1");
  });

  it("하나 지우기와 전체 삭제", () => {
    addRecentSearch("a");
    addRecentSearch("b");
    removeRecentSearch("a");
    expect(readRecentSearches()).toEqual(["b"]);
    clearRecentSearches();
    expect(readRecentSearches()).toEqual([]);
  });

  it("내용이 같으면 같은 배열을 돌려준다 (화면이 불필요하게 다시 그려지지 않게)", () => {
    addRecentSearch("토너");
    expect(readRecentSearches()).toBe(readRecentSearches());
  });

  it("바뀌면 구독자에게 알린다", () => {
    const listener = vi.fn();
    const unsubscribe = subscribeRecentSearches(listener);
    addRecentSearch("토너");
    expect(listener).toHaveBeenCalledTimes(1);
    unsubscribe();
    addRecentSearch("세럼");
    expect(listener).toHaveBeenCalledTimes(1);
  });

  it("저장된 값이 깨져 있으면 빈 목록, 문자열이 아닌 항목은 버린다", () => {
    storage.set(RECENT_SEARCHES_KEY, "{not json");
    expect(readRecentSearches()).toEqual([]);
    storage.set(RECENT_SEARCHES_KEY, JSON.stringify(["토너", 3, null, ""]));
    expect(readRecentSearches()).toEqual(["토너"]);
  });

  it("저장소를 쓸 수 없는 환경에서도 오류 없이 빈 목록", () => {
    vi.stubGlobal("window", fakeWindow(storage, { broken: true }));
    expect(() => addRecentSearch("토너")).not.toThrow();
    expect(readRecentSearches()).toEqual([]);
  });
});
