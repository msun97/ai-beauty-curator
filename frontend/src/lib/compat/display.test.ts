import { describe, expect, it } from "vitest";

import { avoidedRawName, compatHeadline, factorLevel, factorShares, scoreText } from "./display";
import type { CompatFactor } from "./types";

const factor = (over: Partial<CompatFactor>): CompatFactor => ({
  factor: "CONCERN",
  available: true,
  score: 50,
  weight: 40,
  message: "근거",
  ...over,
});

describe("compatHeadline", () => {
  it("잘 맞아요는 닉네임을 붙이고, 없으면 '내 피부'", () => {
    expect(compatHeadline("GOOD", "하린")).toBe("하린님 피부와 잘 맞을 것 같아요");
    expect(compatHeadline("GOOD")).toBe("내 피부와 잘 맞을 것 같아요");
  });

  it("나머지 배지는 배지별 문구", () => {
    expect(compatHeadline("CHECK", "하린")).toBe("확인해 볼 점이 있어요");
    expect(compatHeadline("AVOID")).toBe("기피 성분이 들어 있어요");
    expect(compatHeadline("NO_DATA")).toBe("궁합을 판단하기 어려워요");
  });
});

describe("scoreText", () => {
  it("잘 맞아요는 반올림한 적합도", () => {
    expect(scoreText("GOOD", 86.45)).toBe("적합도 86점");
  });

  it("확인 필요는 참고 점수로", () => {
    expect(scoreText("CHECK", 52.5)).toBe("참고 적합도 53점");
  });

  it("점수가 없거나 기피 성분·데이터 부족이면 보여주지 않는다", () => {
    expect(scoreText("CHECK", null)).toBeNull();
    expect(scoreText("AVOID", 90)).toBeNull();
    expect(scoreText("NO_DATA", null)).toBeNull();
  });
});

describe("factorShares", () => {
  it("뺀 항목을 제외하고 남은 가중치로 다시 나눈다", () => {
    const shares = factorShares([
      factor({ factor: "CONCERN", weight: 40 }),
      factor({ factor: "SKIN_TYPE", weight: 20 }),
      factor({ factor: "PREFERRED", weight: 20 }),
      factor({ factor: "PRICE", weight: 10 }),
      factor({ factor: "REVIEW", available: false, weight: 0 }),
    ]);
    expect(shares).toEqual({ CONCERN: 44, SKIN_TYPE: 22, PREFERRED: 22, PRICE: 11 });
  });

  it("계산에 넣은 항목이 없으면 비어 있다", () => {
    expect(factorShares([factor({ available: false, weight: 0 })])).toEqual({});
  });
});

describe("factorLevel", () => {
  it("점수 구간별 정도", () => {
    expect(factorLevel(factor({ score: 70 }))).toBe("good");
    expect(factorLevel(factor({ score: 50 }))).toBe("mid");
    expect(factorLevel(factor({ score: 0 }))).toBe("low");
    expect(factorLevel(factor({ available: false }))).toBe("off");
  });
});

describe("avoidedRawName", () => {
  it("표기 이름이 다르면 보여준다", () => {
    expect(avoidedRawName({ ingredientId: 1, standardName: "향료", rawName: "퍼퓸" })).toBe("퍼퓸");
  });

  it("띄어쓰기·대소문자만 다르면 보여주지 않는다", () => {
    expect(avoidedRawName({ ingredientId: 1, standardName: "부틸렌글라이콜", rawName: "부틸렌 글라이콜" })).toBeNull();
    expect(avoidedRawName({ ingredientId: 1, standardName: "Fragrance", rawName: " fragrance " })).toBeNull();
  });
});
