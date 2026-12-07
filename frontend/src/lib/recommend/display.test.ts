import { describe, expect, it } from "vitest";

import {
  computedAtText,
  emptyText,
  exclusionMessages,
  hasNotInterested,
  nextFeedback,
  parseRecommendCategory,
  staleNotice,
} from "./display";
import type { RecommendationExclusion } from "./types";

const exclusion = (over: Partial<RecommendationExclusion>): RecommendationExclusion => ({
  total: 0,
  counts: {},
  messages: [],
  ...over,
});

describe("parseRecommendCategory", () => {
  const categories = [{ code: "SERUM" }, { code: "TONER" }];

  it("알려진 카테고리만, 아니면 전체(null)", () => {
    expect(parseRecommendCategory("SERUM", categories)).toBe("SERUM");
    expect(parseRecommendCategory(["TONER", "SERUM"], categories)).toBe("TONER");
    expect(parseRecommendCategory("LIPSTICK", categories)).toBeNull();
    expect(parseRecommendCategory("serum", categories)).toBeNull();
    expect(parseRecommendCategory(undefined, categories)).toBeNull();
  });
});

describe("exclusionMessages", () => {
  it("뺀 상품이 있으면 서버 문구 그대로", () => {
    const messages = ["기피 성분이 포함된 제품 8개를 제외했어요", "관심 없어요 표시한 제품 2개를 제외했어요"];
    expect(exclusionMessages(exclusion({ total: 10, messages }))).toEqual(messages);
  });

  it("뺀 상품이 없거나 빈 문구는 숨긴다", () => {
    expect(exclusionMessages(exclusion({ total: 0, messages: ["남은 문구"] }))).toEqual([]);
    expect(exclusionMessages(exclusion({ total: 1, messages: [" ", "문구"] }))).toEqual(["문구"]);
  });
});

describe("hasNotInterested", () => {
  it("관심 없어요로 뺀 상품이 있을 때만", () => {
    expect(hasNotInterested(exclusion({ counts: { NOT_INTERESTED: 2 } }))).toBe(true);
    expect(hasNotInterested(exclusion({ counts: { NOT_INTERESTED: 0, AVOIDED_INGREDIENT: 3 } }))).toBe(false);
    expect(hasNotInterested(exclusion({}))).toBe(false);
  });
});

describe("staleNotice", () => {
  it("바뀐 게 없으면 null", () => {
    expect(staleNotice({ profileChanged: false, ruleChanged: false })).toBeNull();
  });

  it("무엇이 바뀌었는지에 따라 제목이 다르다", () => {
    expect(staleNotice({ profileChanged: true, ruleChanged: false })?.title).toBe("피부 프로필이 바뀌었어요");
    expect(staleNotice({ profileChanged: false, ruleChanged: true })?.title).toBe("추천 기준이 바뀌었어요");
    expect(staleNotice({ profileChanged: true, ruleChanged: true })?.title).toBe(
      "피부 프로필과 추천 기준이 바뀌었어요",
    );
  });
});

describe("computedAtText", () => {
  it("한국 시간으로 날짜와 시각", () => {
    expect(computedAtText("2026-12-07T06:05:00Z")).toBe("12월 7일 오후 3:05에 추천받았어요");
  });

  it("잘못된 값은 null", () => {
    expect(computedAtText("not-a-date")).toBeNull();
  });
});

describe("nextFeedback", () => {
  it("다른 버튼을 누르면 그 피드백, 눌린 버튼을 다시 누르면 취소", () => {
    expect(nextFeedback(null, "INTERESTED")).toBe("INTERESTED");
    expect(nextFeedback("INTERESTED", "NOT_INTERESTED")).toBe("NOT_INTERESTED");
    expect(nextFeedback("NOT_INTERESTED", "NOT_INTERESTED")).toBeNull();
  });
});

describe("emptyText", () => {
  it("다 빠졌으면 제외 이유를 보라고, 후보가 없으면 기다려 달라고", () => {
    expect(emptyText(exclusion({ total: 3 })).title).toBe("추천할 수 있는 제품이 없어요");
    expect(emptyText(exclusion({ total: 0 })).title).toBe("아직 추천할 제품이 없어요");
  });
});
