import { describe, expect, it } from "vitest";

import {
  activeFilterCount,
  parseSearchParams,
  SEARCH_PAGE_SIZE,
  SEARCH_QUERY_MAX_LENGTH,
  searchApiPath,
  searchPagePath,
} from "./params";

describe("검색 주소 ↔ 상태", () => {
  it("빈 주소는 기본값 (제품 탭, 인기순, 필터 없음)", () => {
    expect(parseSearchParams({})).toEqual({
      q: "",
      tab: "products",
      category: null,
      brandId: null,
      minPrice: null,
      maxPrice: null,
      excludeAvoided: false,
      sort: "POPULAR",
    });
  });

  it("주소의 값을 읽는다 (Next.js searchParams 객체와 URLSearchParams 모두)", () => {
    const raw = {
      q: " 세라마이드 ",
      tab: "ingredients",
      category: "SERUM",
      brandId: "3",
      minPrice: "10000",
      maxPrice: "30000",
      excludeAvoided: "true",
      sort: "PRICE_ASC",
    };
    const expected = {
      q: "세라마이드",
      tab: "ingredients",
      category: "SERUM",
      brandId: 3,
      minPrice: 10000,
      maxPrice: 30000,
      excludeAvoided: true,
      sort: "PRICE_ASC",
    };
    expect(parseSearchParams(raw)).toEqual(expected);
    expect(parseSearchParams(new URLSearchParams(raw))).toEqual(expected);
  });

  it("잘못된 값은 버리고 기본값으로 (백엔드 400을 피함)", () => {
    const params = parseSearchParams({
      tab: "brands",
      category: "serum;drop",
      brandId: "-1",
      minPrice: "1e9",
      maxPrice: "abc",
      excludeAvoided: "yes",
      sort: "RANDOM",
    });
    expect(params).toMatchObject({
      tab: "products",
      category: null,
      brandId: null,
      minPrice: null,
      maxPrice: null,
      excludeAvoided: false,
      sort: "POPULAR",
    });
  });

  it("같은 이름이 여러 번 있으면 첫 번째, 검색어는 최대 길이까지만", () => {
    const params = parseSearchParams({ q: ["토너", "세럼"], category: ["CREAM", "TONER"] });
    expect(params.q).toBe("토너");
    expect(params.category).toBe("CREAM");
    expect(parseSearchParams({ q: "가".repeat(SEARCH_QUERY_MAX_LENGTH + 20) }).q).toHaveLength(SEARCH_QUERY_MAX_LENGTH);
  });

  it("화면 주소는 기본값을 빼고 짧게, 다시 읽으면 같은 상태", () => {
    const base = parseSearchParams({});
    expect(searchPagePath(base)).toBe("/search");
    expect(searchPagePath({ ...base, q: "토너" })).toBe("/search?q=%ED%86%A0%EB%84%88");

    const full = parseSearchParams({
      q: "토너 & 세럼",
      tab: "ingredients",
      category: "TONER",
      minPrice: "0",
      excludeAvoided: "true",
      sort: "LATEST",
    });
    const roundTrip = parseSearchParams(new URLSearchParams(searchPagePath(full).split("?")[1]));
    expect(roundTrip).toEqual(full);
  });

  it("API 주소에는 탭을 넣지 않고 페이지·크기를 붙인다", () => {
    const path = searchApiPath(parseSearchParams({ q: "토너", tab: "ingredients", brandId: "7" }), 2);
    const query = new URLSearchParams(path.split("?")[1]);
    expect(path.startsWith("/api/search?")).toBe(true);
    expect(query.get("tab")).toBeNull();
    expect(query.get("q")).toBe("토너");
    expect(query.get("brandId")).toBe("7");
    expect(query.get("page")).toBe("2");
    expect(query.get("size")).toBe(String(SEARCH_PAGE_SIZE));
  });

  it("필터 버튼 숫자는 브랜드·가격만 센다 (카테고리는 칩으로 보임)", () => {
    const base = parseSearchParams({ q: "토너", category: "TONER" });
    expect(activeFilterCount(base)).toBe(0);
    expect(activeFilterCount({ ...base, brandId: 1 })).toBe(1);
    expect(activeFilterCount({ ...base, brandId: 1, minPrice: 1000 })).toBe(2);
    expect(activeFilterCount({ ...base, maxPrice: 5000 })).toBe(1);
  });
});
