import { describe, expect, it } from "vitest";

import { EMPTY_DRAFT } from "./onboardingDraft";
import { PENDING_PROFILE_TTL_MS, parsePendingProfile } from "./pendingProfile";

const NOW = Date.parse("2026-12-02T00:00:00Z");
const DRAFT = { ...EMPTY_DRAFT, skinType: "OILY" as const, concerns: ["PORE"] };

describe("pendingProfile", () => {
  it("보관 기간(1일) 안의 값은 되살린다", () => {
    const raw = JSON.stringify({ savedAt: NOW - PENDING_PROFILE_TTL_MS, draft: DRAFT });
    expect(parsePendingProfile(raw, NOW)).toEqual(DRAFT);
  });

  it("보관 기간이 지났거나, 저장 시각이 미래거나, 형식이 틀리면 버린다", () => {
    expect(parsePendingProfile(JSON.stringify({ savedAt: NOW - PENDING_PROFILE_TTL_MS - 1, draft: DRAFT }), NOW)).toBeNull();
    expect(parsePendingProfile(JSON.stringify({ savedAt: NOW + 60_000, draft: DRAFT }), NOW)).toBeNull();
    expect(parsePendingProfile(JSON.stringify({ draft: DRAFT }), NOW)).toBeNull();
    expect(parsePendingProfile("oops", NOW)).toBeNull();
    expect(parsePendingProfile(null, NOW)).toBeNull();
  });

  it("피부 타입이 없는 값은 저장할 수 없어 버린다", () => {
    expect(parsePendingProfile(JSON.stringify({ savedAt: NOW, draft: EMPTY_DRAFT }), NOW)).toBeNull();
  });
});
