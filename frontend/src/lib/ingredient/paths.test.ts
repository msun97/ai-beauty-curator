import { describe, expect, it } from "vitest";

import { INGREDIENT_PRODUCTS_PAGE_SIZE, ingredientProductsPath, parseSort } from "./paths";

describe("성분별 상품 목록 주소", () => {
  it("정렬·페이지·크기를 붙인다", () => {
    const path = ingredientProductsPath(12, "PRICE_ASC", 2);
    const query = new URLSearchParams(path.split("?")[1]);
    expect(path.startsWith("/api/ingredients/12/products?")).toBe(true);
    expect(query.get("sort")).toBe("PRICE_ASC");
    expect(query.get("page")).toBe("2");
    expect(query.get("size")).toBe(String(INGREDIENT_PRODUCTS_PAGE_SIZE));
  });

  it("주소의 정렬값은 아는 값만, 아니면 인기순", () => {
    expect(parseSort("LATEST")).toBe("LATEST");
    expect(parseSort(["PRICE_DESC", "LATEST"])).toBe("PRICE_DESC");
    expect(parseSort("RANDOM")).toBe("POPULAR");
    expect(parseSort(undefined)).toBe("POPULAR");
  });
});
