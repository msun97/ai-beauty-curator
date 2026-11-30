import { describe, expect, it } from "vitest";

import { formatConsentDate } from "./skinConsent";

describe("formatConsentDate", () => {
  it("한국 시간 기준 날짜로 보여준다 (UTC 자정 전후도 한국 날짜)", () => {
    expect(formatConsentDate("2026-11-30T03:00:00Z")).toBe("2026년 11월 30일");
    expect(formatConsentDate("2026-11-29T16:00:00Z")).toBe("2026년 11월 30일");
  });

  it("값이 없거나 잘못됐으면 null", () => {
    expect(formatConsentDate(null)).toBeNull();
    expect(formatConsentDate(undefined)).toBeNull();
    expect(formatConsentDate("not-a-date")).toBeNull();
  });
});
