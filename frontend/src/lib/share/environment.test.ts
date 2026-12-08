import { describe, expect, it } from "vitest";

import { isInAppBrowser, isIOS, saveSupport } from "./environment";

const UA = {
  kakao:
    "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 KAKAOTALK 10.8.0",
  instagram:
    "Mozilla/5.0 (Linux; Android 14; SM-S918N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36 Instagram 350.0",
  iosSafari:
    "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1",
  ipad: "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15",
  samsung:
    "Mozilla/5.0 (Linux; Android 14; SM-S918N) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/27.0 Chrome/125.0 Mobile Safari/537.36",
  desktopChrome:
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36",
};

describe("카드 이미지 저장 방법 (FR-SHR-03·04)", () => {
  it("앱 안 브라우저는 내려받기 대신 길게 눌러 저장", () => {
    expect(isInAppBrowser(UA.kakao)).toBe(true);
    expect(isInAppBrowser(UA.instagram)).toBe(true);
    expect(saveSupport(UA.kakao)).toEqual({ canDownload: false, longPressHint: true });
  });

  it("iOS Safari는 저장 버튼과 길게 눌러 사진에 저장하는 방법을 함께", () => {
    expect(saveSupport(UA.iosSafari)).toEqual({ canDownload: true, longPressHint: true });
  });

  it("iPad는 Macintosh라고 알려 와도 터치를 지원하면 iOS로 본다", () => {
    expect(isIOS(UA.ipad, 5)).toBe(true);
    expect(isIOS(UA.ipad, 0)).toBe(false);
  });

  it("삼성 인터넷·데스크톱은 저장 버튼만", () => {
    expect(saveSupport(UA.samsung)).toEqual({ canDownload: true, longPressHint: false });
    expect(saveSupport(UA.desktopChrome)).toEqual({ canDownload: true, longPressHint: false });
  });
});
