import { describe, expect, it } from "vitest";

import { ApiError } from "@/lib/api/errors";

import { badgeStateFromError } from "./badgeState";

const apiError = (status: number, code: string) => new ApiError({ status, code, message: "오류" });

describe("badgeStateFromError", () => {
  it("비회원·로그인 만료는 로그인 안내", () => {
    expect(badgeStateFromError(apiError(401, "UNAUTHORIZED"))).toEqual({ kind: "guest" });
  });

  it("프로필 없음과 동의 철회는 각각 안내", () => {
    expect(badgeStateFromError(apiError(404, "SKIN_PROFILE_NOT_FOUND"))).toEqual({ kind: "noProfile" });
    expect(badgeStateFromError(apiError(403, "SKIN_DATA_CONSENT_REQUIRED"))).toEqual({ kind: "noConsent" });
  });

  it("그 밖의 실패는 배지 없이", () => {
    expect(badgeStateFromError(apiError(500, "INTERNAL_ERROR"))).toEqual({ kind: "unavailable" });
    expect(badgeStateFromError(new Error("network"))).toEqual({ kind: "unavailable" });
  });
});
