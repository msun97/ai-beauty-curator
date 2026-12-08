import { describe, expect, it } from "vitest";

import { comparePath, parseCompareIds } from "./paths";

describe("비교 화면 주소", () => {
  it("열 순서대로 ids에 넣고, 없으면 /compare", () => {
    expect(comparePath([3, 1, 2])).toBe("/compare?ids=3,1,2");
    expect(comparePath([])).toBe("/compare");
  });

  it("양의 정수만 중복 없이 순서대로 읽고 최대 개수에서 자른다", () => {
    expect(parseCompareIds("3,1,2", 3)).toEqual([3, 1, 2]);
    expect(parseCompareIds("3, 3 ,abc,0,-1,1.5,7,8,9", 3)).toEqual([3, 7, 8]);
    expect(parseCompareIds(["5,6", "7"], 3)).toEqual([5, 6]);
    expect(parseCompareIds(undefined, 3)).toEqual([]);
    expect(parseCompareIds("", 3)).toEqual([]);
  });
});
