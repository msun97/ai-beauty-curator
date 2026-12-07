import { describe, expect, it } from "vitest";

import { basisText, criteriaItems, formatRank, growthReasons, rankMove, shortProof, weekLabel } from "./display";
import type { TrendBasis } from "./types";

describe("formatRank", () => {
  it("두 자리로 채운다", () => {
    expect(formatRank(1)).toBe("01");
    expect(formatRank(10)).toBe("10");
    expect(formatRank(100)).toBe("100");
  });
});

describe("rankMove", () => {
  it("상승·하락은 지난주와의 차이를 보여준다", () => {
    expect(rankMove({ rank: 1, rankChange: "UP", previousRank: 13 })).toEqual({
      change: "UP",
      text: "▲12",
      label: "지난주보다 12계단 상승",
    });
    expect(rankMove({ rank: 4, rankChange: "DOWN", previousRank: 3 }).text).toBe("▼1");
  });

  it("신규와 유지", () => {
    expect(rankMove({ rank: 2, rankChange: "NEW", previousRank: null }).text).toBe("NEW");
    expect(rankMove({ rank: 2, rankChange: "SAME", previousRank: 2 })).toMatchObject({ text: "–", label: "지난주와 같은 순위" });
  });
});

describe("growthReasons", () => {
  it("있는 신호만 근거로 쓰고, 100% 이상은 배수로 읽는다", () => {
    expect(growthReasons({ searchGrowthRate: 32, serviceGrowthRate: null })).toEqual(["검색량 32% 증가"]);
    expect(growthReasons({ searchGrowthRate: 32.4, serviceGrowthRate: 100 })).toEqual([
      "검색량 32% 증가",
      "서비스 내 관심 2배 증가",
    ]);
    expect(growthReasons({ searchGrowthRate: 150, serviceGrowthRate: null })).toEqual(["검색량 2.5배 증가"]);
  });

  it("감소와 변화 없음, 신호 없음", () => {
    expect(growthReasons({ searchGrowthRate: -10, serviceGrowthRate: 0.2 })).toEqual([
      "검색량 10% 감소",
      "서비스 내 관심 변화 없음",
    ]);
    expect(growthReasons({ searchGrowthRate: null, serviceGrowthRate: null })).toEqual([]);
  });
});

describe("shortProof", () => {
  it("더 많이 늘어난 신호 하나를 짧게 보여준다", () => {
    expect(shortProof({ searchGrowthRate: 48, serviceGrowthRate: null })).toBe("검색량 48%↑");
    expect(shortProof({ searchGrowthRate: 48, serviceGrowthRate: 100 })).toBe("관심 2배↑");
  });

  it("늘어난 신호가 없으면 null", () => {
    expect(shortProof({ searchGrowthRate: -5, serviceGrowthRate: null })).toBeNull();
    expect(shortProof({ searchGrowthRate: 0.3, serviceGrowthRate: null })).toBeNull();
    expect(shortProof({ searchGrowthRate: null, serviceGrowthRate: null })).toBeNull();
  });
});

describe("weekLabel", () => {
  it("월요일 날짜로 그 달의 몇째 주인지", () => {
    expect(weekLabel("2026-11-02")).toBe("11월 1주");
    expect(weekLabel("2026-11-09")).toBe("11월 2주");
    expect(weekLabel("2026-11-30")).toBe("11월 5주");
  });

  it("잘못된 값이면 null", () => {
    expect(weekLabel("2026/11/09")).toBeNull();
    expect(weekLabel("2026-13-01")).toBeNull();
  });
});

describe("basisText", () => {
  const basis: TrendBasis = {
    snapshotId: 1,
    periodStart: "2026-11-09",
    periodEnd: "2026-11-15",
    methodVersion: "1.0",
    delayed: false,
  };

  it("정상이면 기준 주와 업데이트 주기", () => {
    expect(basisText(basis)).toEqual({ delayed: false, text: "11월 2주 기준 · 매주 월요일 업데이트" });
  });

  it("지연이면 지난 기준으로 보여준다고 알린다", () => {
    const result = basisText({ ...basis, delayed: true });
    expect(result.delayed).toBe(true);
    expect(result.text).toContain("지난 기준(11월 2주)");
  });
});

describe("criteriaItems", () => {
  it("가중치·기준값을 문구에 넣는다", () => {
    const text = criteriaItems({
      methodVersion: "1.0",
      searchWeight: 70,
      serviceWeight: 30,
      baseWeeks: 4,
      growthCap: 200,
      minSearchBase: 1,
      minServiceBase: 5,
      maxItems: 100,
    })
      .map((i) => i.body)
      .join("\n");
    expect(text).toContain("외부 검색량 증가율(70%)");
    expect(text).toContain("증가율(30%)");
    expect(text).toContain("직전 4주 평균");
    expect(text).toContain("200% 이상");
    expect(text).toContain("최대 100위");
    expect(text).toContain("v1.0");
  });
});
