import { describe, expect, it } from "vitest";

import { clientIp, isRateLimitedPath, relayRequestHeaders } from "./clientIpRelay";

const SECRET = "relay-secret-0123456789-0123456789";

describe("isRateLimitedPath", () => {
  it("백엔드가 IP로 횟수를 세는 경로만 고른다", () => {
    expect(isRateLimitedPath("/api/auth/login")).toBe(true);
    expect(isRateLimitedPath("/api/auth/password-reset/request")).toBe(true);
    expect(isRateLimitedPath("/api/auth/refresh")).toBe(false);
    expect(isRateLimitedPath("/api/auth/login/extra")).toBe(false);
  });
});

describe("clientIp", () => {
  it("X-Real-IP를 먼저, 없으면 X-Forwarded-For의 첫 값을 쓴다", () => {
    expect(clientIp(new Headers({ "x-real-ip": "198.51.100.7", "x-forwarded-for": "1.1.1.1" }))).toBe("198.51.100.7");
    expect(clientIp(new Headers({ "x-forwarded-for": " 198.51.100.7 , 10.0.0.1" }))).toBe("198.51.100.7");
    expect(clientIp(new Headers())).toBeNull();
  });
});

describe("relayRequestHeaders", () => {
  it("비밀값과 사용자 IP를 담고, 다른 헤더(쿠키 등)는 그대로 둔다", () => {
    const headers = relayRequestHeaders(new Headers({ "x-real-ip": "198.51.100.7", cookie: "a=1" }), SECRET);
    expect(headers.get("x-relay-secret")).toBe(SECRET);
    expect(headers.get("x-relay-client-ip")).toBe("198.51.100.7");
    expect(headers.get("cookie")).toBe("a=1");
  });

  it("브라우저가 꾸며 보낸 중계 헤더는 실제 값으로 덮어쓴다", () => {
    const forged = new Headers({ "x-real-ip": "198.51.100.7", "x-relay-client-ip": "1.1.1.1", "x-relay-secret": "guess" });
    const headers = relayRequestHeaders(forged, SECRET);
    expect(headers.get("x-relay-client-ip")).toBe("198.51.100.7");
    expect(headers.get("x-relay-secret")).toBe(SECRET);
  });

  it("비밀값이 없으면(로컬) 중계 헤더를 지우기만 한다", () => {
    const forged = new Headers({ "x-real-ip": "198.51.100.7", "x-relay-client-ip": "1.1.1.1", "x-relay-secret": "guess" });
    for (const secret of [undefined, "", "  "]) {
      const headers = relayRequestHeaders(forged, secret);
      expect(headers.has("x-relay-client-ip")).toBe(false);
      expect(headers.has("x-relay-secret")).toBe(false);
    }
  });

  it("사용자 IP를 모르면 비밀값도 보내지 않는다", () => {
    const headers = relayRequestHeaders(new Headers(), SECRET);
    expect(headers.has("x-relay-secret")).toBe(false);
  });
});
