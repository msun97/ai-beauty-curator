import { describe, expect, it } from "vitest";

import { bookmarkButtonLabel, savedOnLabel } from "./display";

describe("북마크 표시 (FR-SHR-01)", () => {
  it("버튼 이름은 눌렀을 때 일어날 일", () => {
    expect(bookmarkButtonLabel(false)).toBe("저장하기");
    expect(bookmarkButtonLabel(true)).toBe("저장 해제");
  });

  it("저장한 날은 한국 시간으로", () => {
    expect(savedOnLabel("2026-12-07T15:30:00Z")).toBe("2026년 12월 8일 저장");
    expect(savedOnLabel("2026-12-07T14:59:00Z")).toBe("2026년 12월 7일 저장");
  });

  it("값이 없거나 이상하면 null", () => {
    expect(savedOnLabel(undefined)).toBeNull();
    expect(savedOnLabel("not-a-date")).toBeNull();
  });
});
