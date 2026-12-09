import { describe, expect, it } from "vitest";

import {
  compareHeadline,
  compatCellPlaceholder,
  compatGateOf,
  summarizeIngredients,
  topicTrends,
  unavailableMessage,
  visibleChips,
} from "./compareDisplay";
import type { CompareIngredient } from "./types";

const line = (order: number, over: Partial<CompareIngredient>): CompareIngredient => ({
  order,
  rawName: `원료${order}`,
  ingredientId: order,
  standardName: `성분${order}`,
  common: false,
  avoided: false,
  ...over,
});

describe("비교 화면 표시 (FR-CMP-02)", () => {
  it("전성분을 표시 순서대로 공통·차이·기피로 나누고, 매칭 전 성분은 따로 센다", () => {
    const summary = summarizeIngredients([
      line(1, { common: true, standardName: "정제수" }),
      line(2, { standardName: "나이아신아마이드" }),
      line(3, { ingredientId: null, standardName: null, rawName: "모르는원료" }),
      line(4, { common: true, standardName: "글리세린" }),
      line(5, { standardName: "리모넨", avoided: true }),
    ]);
    expect(summary).toEqual({
      common: ["정제수", "글리세린"],
      different: ["나이아신아마이드", "리모넨"],
      avoided: ["리모넨"],
      unmatched: 1,
    });
  });

  it("같은 표준 성분이 두 번 적혀 있으면 한 번만", () => {
    const summary = summarizeIngredients([
      line(1, { ingredientId: 7, standardName: "향료", avoided: true }),
      line(2, { ingredientId: 7, standardName: "향료", rawName: "퍼퓸", avoided: true }),
    ]);
    expect(summary.different).toEqual(["향료"]);
    expect(summary.avoided).toEqual(["향료"]);
  });

  it("리뷰 주제별 긍정·부정 비율, 말한 리뷰가 없으면 null, 10건 미만이면 참고용", () => {
    expect(
      topicTrends([
        { topic: "MOISTURE", label: "보습", positive: 30, neutral: 5, negative: 5 },
        { topic: "SCENT", label: "향", positive: 1, neutral: 0, negative: 2 },
        { topic: "PRICE", label: "가격", positive: 0, neutral: 0, negative: 0 },
      ]),
    ).toEqual([
      { topic: "MOISTURE", label: "보습", total: 40, positiveRate: 75, negativeRate: 13, lowSample: false },
      { topic: "SCENT", label: "향", total: 3, positiveRate: 33, negativeRate: 67, lowSample: true },
      { topic: "PRICE", label: "가격", total: 0, positiveRate: null, negativeRate: null, lowSample: false },
    ]);
  });

  it("궁합 상태를 상품 상세와 같은 안내 이유로 바꾼다", () => {
    expect(compatGateOf("AVAILABLE")).toBeNull();
    expect(compatGateOf("LOGIN_REQUIRED")).toBe("guest");
    expect(compatGateOf("PROFILE_REQUIRED")).toBe("noProfile");
    expect(compatGateOf("CONSENT_REQUIRED")).toBe("noConsent");
    expect(compatCellPlaceholder("LOGIN_REQUIRED")).toBe("로그인하면 볼 수 있어요");
  });

  it("안내 문구", () => {
    expect(compareHeadline(1)).toContain("하나 더");
    expect(compareHeadline(3)).toBe("제품 3개의 정보를 한눈에 비교해요");
    expect(unavailableMessage(2)).toContain("2개");
  });

  it("성분 칩은 정해진 개수까지, 기피 성분은 뒤에 있어도 늘 보인다", () => {
    const names = ["a", "b", "c", "d", "e"];
    expect(visibleChips(names, [], 3)).toEqual({ shown: ["a", "b", "c"], hidden: 2 });
    expect(visibleChips(names, ["e"], 3)).toEqual({ shown: ["a", "b", "e"], hidden: 2 });
    expect(visibleChips(["a"], [], 3)).toEqual({ shown: ["a"], hidden: 0 });
  });
});
