import { describe, expect, it } from "vitest";

import { dataIssueMessages, formatDate, parseId } from "./display";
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
