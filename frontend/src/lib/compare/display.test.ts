import { describe, expect, it } from "vitest";

import { addedMessage, COMPARE_FULL_MESSAGE, compareButtonLabel, MIXED_CATEGORY_MESSAGE, notAddedMessage } from "./display";

describe("비교 목록 안내 (FR-CMP-01)", () => {
  it("담으면 개수를, 카테고리가 섞였으면 그 안내를 붙인다", () => {
    expect(addedMessage({ status: "added", count: 2, mixedCategory: false })).toBe("비교 목록에 담았어요 (2/3).");
    expect(addedMessage({ status: "added", count: 2, mixedCategory: true })).toBe(
      `비교 목록에 담았어요 (2/3). ${MIXED_CATEGORY_MESSAGE}`,
    );
    expect(addedMessage({ status: "exists", count: 2, mixedCategory: true })).toBe("이미 비교 목록에 있어요.");
  });

  it("가득 찼을 때는 최대 개수와 빼는 방법을 알린다", () => {
    expect(COMPARE_FULL_MESSAGE).toContain("최대 3개");
  });

  it("버튼 글자", () => {
    expect(compareButtonLabel(false, 1)).toBe("비교에 담기");
    expect(compareButtonLabel(true, 2)).toBe("비교 보기 (2/3)");
  });

  it("옮기지 못한 상품이 없으면 안내하지 않는다", () => {
    expect(notAddedMessage(0)).toBeNull();
    expect(notAddedMessage(2)).toContain("2개");
  });
});
