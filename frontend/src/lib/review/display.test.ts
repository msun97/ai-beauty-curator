import { describe, expect, it } from "vitest";

import { evidenceMeta, formatAnalyzedAt, formatReviewPeriod, reviewScopeParts } from "./display";

describe("분석 시각 (FR-REV-04)", () => {
  it("UTC 시각을 한국 시간으로 보여준다", () => {
    expect(formatAnalyzedAt("2026-12-08T00:00:00Z")).toBe("2026년 12월 8일 오전 9:00");
  });

  it("한국 시간으로 날짜가 넘어가면 다음 날", () => {
    expect(formatAnalyzedAt("2026-12-08T15:30:00Z")).toBe("2026년 12월 9일 오전 12:30");
  });

  it("잘못된 값이면 null", () => {
    expect(formatAnalyzedAt("어제")).toBeNull();
  });
});

describe("리뷰 기간", () => {
  it("시작 ~ 끝", () => {
    expect(formatReviewPeriod("2026-06-01", "2026-11-30")).toBe("2026. 06. 01. ~ 2026. 11. 30.");
  });

  it("하루뿐이면 날짜 하나", () => {
    expect(formatReviewPeriod("2026-11-30", "2026-11-30")).toBe("2026. 11. 30.");
  });

  it("한쪽만 알면 아는 날짜만, 둘 다 모르면 null", () => {
    expect(formatReviewPeriod(null, "2026-11-30")).toBe("2026. 11. 30.");
    expect(formatReviewPeriod(null, null)).toBeNull();
  });
});

describe("분석 범위 한 줄", () => {
  it("리뷰 수, 기간, 분석 시각", () => {
    expect(
      reviewScopeParts({
        reviewCount: 1240,
        periodStart: "2026-06-01",
        periodEnd: "2026-11-30",
        analyzedAt: "2026-12-08T00:00:00Z",
      }),
    ).toEqual(["리뷰 1,240건", "2026. 06. 01. ~ 2026. 11. 30.", "2026년 12월 8일 오전 9:00 분석"]);
  });

  it("작성일을 모두 모르면 기간을 뺀다", () => {
    expect(
      reviewScopeParts({ reviewCount: 3, periodStart: null, periodEnd: null, analyzedAt: "2026-12-08T00:00:00Z" }),
    ).toEqual(["리뷰 3건", "2026년 12월 8일 오전 9:00 분석"]);
  });
});

describe("근거 리뷰 출처", () => {
  it("출처 · 작성일", () => {
    expect(evidenceMeta({ sourceName: "올리브영", writtenAt: "2026-11-20" })).toBe("올리브영 · 2026. 11. 20.");
  });

  it("작성일을 모르면 출처만", () => {
    expect(evidenceMeta({ sourceName: "올리브영", writtenAt: null })).toBe("올리브영");
  });
});
