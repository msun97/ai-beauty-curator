import { describe, expect, it } from "vitest";

import { googleStartUrl, socialLoginErrorMessage } from "./socialLogin";

describe("googleStartUrl", () => {
  it("돌아갈 화면이 없거나 홈이면 next 없이 시작한다", () => {
    expect(googleStartUrl(null)).toBe("/api/auth/oauth/google/start");
    expect(googleStartUrl("/")).toBe("/api/auth/oauth/google/start");
  });

  it("내부 경로는 인코딩해 next로 넘긴다", () => {
    expect(googleStartUrl("/products/1?tab=review")).toBe(
      "/api/auth/oauth/google/start?next=%2Fproducts%2F1%3Ftab%3Dreview",
    );
  });

  it("외부 주소·로그인 화면은 넘기지 않는다", () => {
    expect(googleStartUrl("https://evil.example")).toBe("/api/auth/oauth/google/start");
    expect(googleStartUrl("//evil.example")).toBe("/api/auth/oauth/google/start");
    expect(googleStartUrl("/login")).toBe("/api/auth/oauth/google/start");
  });
});

describe("socialLoginErrorMessage", () => {
  it("코드가 없으면 null", () => {
    expect(socialLoginErrorMessage(null, "login")).toBeNull();
    expect(socialLoginErrorMessage("", "login")).toBeNull();
  });

  it("화면에 따라 문구가 다르다", () => {
    expect(socialLoginErrorMessage("CANCELLED", "login")).toBe("구글 로그인을 취소했어요.");
    expect(socialLoginErrorMessage("CANCELLED", "reauth")).toBe("구글 본인 확인을 취소했어요.");
    expect(socialLoginErrorMessage("UNAVAILABLE", "login")).toContain("이메일로 로그인");
  });

  it("모르는 코드는 일반 안내 (객체 기본 속성 이름도 코드로 보지 않는다)", () => {
    expect(socialLoginErrorMessage("SOMETHING", "login")).toBe("구글 계정 확인 중 문제가 생겼어요. 다시 시도해 주세요.");
    expect(socialLoginErrorMessage("toString", "login")).toBe("구글 계정 확인 중 문제가 생겼어요. 다시 시도해 주세요.");
  });
});
