import { describe, expect, it } from "vitest";

import type { IngredientPreferences } from "@/lib/search/types";

import { dataIssueMessages, formatDate, markIngredients, parseId, safeExternalUrl } from "./display";
import type { ProductIngredient } from "./types";

const matched = (order: number): ProductIngredient => ({
  order,
  rawName: `성분${order}`,
  ingredientId: order,
  standardName: `성분${order}`,
});
const unmatched = (order: number): ProductIngredient => ({
  order,
  rawName: `미확인${order}`,
  ingredientId: null,
  standardName: null,
});

describe("데이터 부족 문구 (FR-PRD-03)", () => {
  it("정보가 충분하면 문구 없음", () => {
    expect(dataIssueMessages({ dataStatus: { sufficient: true, issues: [] }, ingredients: [matched(1)] })).toEqual([]);
  });

  it("전성분 부족, 확인되지 않은 성분 수를 알려준다", () => {
    expect(
      dataIssueMessages({
        dataStatus: { sufficient: false, issues: ["INGREDIENTS_INCOMPLETE", "UNMATCHED_INGREDIENTS"] },
        ingredients: [matched(1), unmatched(2), unmatched(3)],
      }),
    ).toEqual(["전성분 정보가 없거나 일부만 있어요.", "아직 확인되지 않은 성분이 2개 있어요."]);
  });
});

describe("formatDate", () => {
  it("날짜만 있는 값은 그 날짜 그대로 (시간대 때문에 하루 밀리지 않음)", () => {
    expect(formatDate("2026-11-20")).toBe("2026. 11. 20.");
  });

  it("ISO 시각은 한국 시간 기준 날짜", () => {
    expect(formatDate("2026-11-19T16:00:00Z")).toBe("2026. 11. 20.");
  });

  it("없거나 잘못된 값은 null", () => {
    expect(formatDate(null)).toBeNull();
    expect(formatDate("어제")).toBeNull();
  });
});

describe("parseId", () => {
  it("1 이상의 정수만 받는다", () => {
    expect(parseId("42")).toBe(42);
    for (const raw of ["0", "-1", "1.5", "abc", "", "007", "1".repeat(20)]) {
      expect(parseId(raw), raw).toBeNull();
    }
  });
});

describe("markIngredients (선호·기피 표시)", () => {
  const prefs = (preferred: number[], avoided: number[]): IngredientPreferences => ({
    preferred: {
      limit: 10,
      items: preferred.map((ingredientId) => ({ ingredientId, standardName: "", createdAt: "" })),
    },
    avoided: { limit: 20, items: avoided.map((ingredientId) => ({ ingredientId, standardName: "", createdAt: "" })) },
  });

  it("비회원이면 표시 없음", () => {
    const result = markIngredients([matched(1), matched(2)], null);
    expect(result.items.map((i) => i.preference)).toEqual([null, null]);
    expect(result.preferredCount).toBe(0);
    expect(result.avoidedCount).toBe(0);
  });

  it("선호·기피를 표시하고, 매칭 안 된 성분은 표시하지 않는다", () => {
    const result = markIngredients([matched(1), matched(2), unmatched(3), matched(4)], prefs([1], [4]));
    expect(result.items.map((i) => i.preference)).toEqual(["PREFERRED", null, null, "AVOIDED"]);
    expect(result.preferredCount).toBe(1);
    expect(result.avoidedCount).toBe(1);
  });

  it("같은 표준 성분이 여러 줄이면 한 번만 센다", () => {
    const twice: ProductIngredient = { order: 5, rawName: "다른 표기", ingredientId: 4, standardName: "성분4" };
    expect(markIngredients([matched(4), twice], prefs([], [4])).avoidedCount).toBe(1);
  });
});

describe("safeExternalUrl", () => {
  it("http(s)만 링크로, 그 밖의 형식은 null", () => {
    expect(safeExternalUrl("https://example.com/a")).toBe("https://example.com/a");
    expect(safeExternalUrl("javascript:alert(1)")).toBeNull();
    expect(safeExternalUrl("not a url")).toBeNull();
    expect(safeExternalUrl(null)).toBeNull();
  });
});
