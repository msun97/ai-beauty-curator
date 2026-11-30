import { describe, expect, it } from "vitest";

import { formatCount, formatPrice } from "./format";

describe("format", () => {
  it("가격은 천 단위 쉼표와 '원', 모르면 null", () => {
    expect(formatPrice(21000)).toBe("21,000원");
    expect(formatPrice(0)).toBe("0원");
    expect(formatPrice(null)).toBeNull();
    expect(formatPrice(undefined)).toBeNull();
  });

  it("개수는 천 단위 쉼표", () => {
    expect(formatCount(1234)).toBe("1,234");
  });
});
