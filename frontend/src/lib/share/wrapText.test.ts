import { describe, expect, it } from "vitest";

import { wrapText } from "./wrapText";

/** 글자 하나를 폭 1로 본다 */
const measure = (s: string) => Array.from(s).length;

describe("wrapText", () => {
  it("한 줄에 들어가면 그대로", () => {
    expect(wrapText("수분 세럼", 10, measure, 2)).toEqual(["수분 세럼"]);
  });

  it("띄어쓰기에서 먼저 나눈다", () => {
    expect(wrapText("건조 고민에 맞는 성분이 들어 있어요", 8, measure, 5)).toEqual([
      "건조 고민에",
      "맞는 성분이",
      "들어 있어요",
    ]);
  });

  it("한 줄보다 긴 낱말은 글자 단위로 나눈다", () => {
    expect(wrapText("하이드로겐에이티드레시틴", 5, measure, 5)).toEqual(["하이드로겐", "에이티드레", "시틴"]);
  });

  it("줄 수를 넘으면 마지막 줄을 …로 줄인다", () => {
    expect(wrapText("가나다 라마바 사아자 차카타 파하", 7, measure, 2)).toEqual(["가나다 라마바", "사아자 차카…"]);
  });
});
