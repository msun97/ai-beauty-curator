import { describe, expect, it } from "vitest";

import { publicSiteHost, resolveSiteUrl } from "./site";

describe("resolveSiteUrl (공유 미리보기의 기준 주소)", () => {
  it("SITE_URL이 있으면 그것을 쓴다", () => {
    expect(resolveSiteUrl({ SITE_URL: "https://pickly.example.com", VERCEL_URL: "x.vercel.app" }).href).toBe(
      "https://pickly.example.com/",
    );
  });

  it("없으면 Vercel 운영 주소 → 배포별 주소 순서", () => {
    expect(
      resolveSiteUrl({ VERCEL_PROJECT_PRODUCTION_URL: "pickly.vercel.app", VERCEL_URL: "x.vercel.app" }).href,
    ).toBe("https://pickly.vercel.app/");
    expect(resolveSiteUrl({ VERCEL_URL: "pickly-abc.vercel.app" }).href).toBe("https://pickly-abc.vercel.app/");
  });

  it("아무것도 없거나 잘못된 값이면 로컬 주소", () => {
    expect(resolveSiteUrl({}).href).toBe("http://localhost:3100/");
    expect(resolveSiteUrl({ SITE_URL: "not a url" }).href).toBe("http://localhost:3100/");
    expect(resolveSiteUrl({ SITE_URL: "javascript:alert(1)" }).href).toBe("http://localhost:3100/");
  });
});

describe("publicSiteHost (공유 카드에 찍을 주소)", () => {
  it("실제 배포 주소일 때만 호스트를 돌려준다", () => {
    expect(publicSiteHost({ SITE_URL: "https://pickly.example.com/" })).toBe("pickly.example.com");
    expect(publicSiteHost({ VERCEL_PROJECT_PRODUCTION_URL: "pickly.vercel.app" })).toBe("pickly.vercel.app");
  });

  it("배포별 주소·로컬·잘못된 값이면 null", () => {
    expect(publicSiteHost({ VERCEL_URL: "pickly-abc.vercel.app" })).toBeNull();
    expect(publicSiteHost({})).toBeNull();
    expect(publicSiteHost({ SITE_URL: "javascript:alert(1)" })).toBeNull();
  });
});
