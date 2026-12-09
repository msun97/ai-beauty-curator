import { describe, expect, it } from "vitest";

import { parseTrendTab, trendApiPath, trendPagePath } from "./paths";

describe("trendApiPath", () => {
  it("첫 페이지는 snapshotId 없이", () => {
    expect(trendApiPath("products", 0)).toBe("/api/trends/products?page=0&size=20");
  });

  it("다음 페이지는 같은 스냅샷으로", () => {
    expect(trendApiPath("ingredients", 2, 7)).toBe("/api/trends/ingredients?page=2&size=20&snapshotId=7");
  });
});

describe("parseTrendTab / trendPagePath", () => {
  it("성분 탭이 아니면 상품 탭", () => {
    expect(parseTrendTab("ingredients")).toBe("ingredients");
    expect(parseTrendTab(["ingredients", "products"])).toBe("ingredients");
    expect(parseTrendTab("weird")).toBe("products");
    expect(parseTrendTab(undefined)).toBe("products");
  });

  it("상품 탭 주소는 /", () => {
    expect(trendPagePath("products")).toBe("/");
    expect(trendPagePath("ingredients")).toBe("/?tab=ingredients");
  });
});
