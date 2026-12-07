import { describe, expect, it } from "vitest";

import { ApiError } from "@/lib/api/errors";

import { badgeStateFromError, compatGateFromError } from "./badgeState";

const apiError = (status: number, code: string) => new ApiError({ status, code, message: "오류" });

describe("compatGateFromError", () => {
  it("비회원·로그인 만료는 로그인 안내", () => {
    expect(compatGateFromError(apiError(401, "UNAUTHORIZED"))).toBe("guest");
  });

  it("프로필 없음과 동의 철회는 각각 안내 (프로필 없음 404를 상품 없음으로 보지 않는다)", () => {
    expect(compatGateFromError(apiError(404, "SKIN_PROFILE_NOT_FOUND"))).toBe("noProfile");
    expect(compatGateFromError(apiError(403, "SKIN_DATA_CONSENT_REQUIRED"))).toBe("noConsent");
  });

  it("상품이 없으면 notFound", () => {
    expect(compatGateFromError(apiError(404, "NOT_FOUND"))).toBe("notFound");
  });

  it("그 밖의 실패는 unavailable", () => {
    expect(compatGateFromError(apiError(500, "INTERNAL_ERROR"))).toBe("unavailable");
    expect(compatGateFromError(new Error("network"))).toBe("unavailable");
  });
});

describe("badgeStateFromError", () => {
  it("안내 상태는 그대로", () => {
    expect(badgeStateFromError(apiError(401, "UNAUTHORIZED"))).toEqual({ kind: "guest" });
    expect(badgeStateFromError(apiError(404, "SKIN_PROFILE_NOT_FOUND"))).toEqual({ kind: "noProfile" });
    expect(badgeStateFromError(apiError(403, "SKIN_DATA_CONSENT_REQUIRED"))).toEqual({ kind: "noConsent" });
  });

  it("목록에서는 상품 없음도 배지 없이", () => {
    expect(badgeStateFromError(apiError(404, "NOT_FOUND"))).toEqual({ kind: "unavailable" });
    expect(badgeStateFromError(apiError(500, "INTERNAL_ERROR"))).toEqual({ kind: "unavailable" });
  });
});
