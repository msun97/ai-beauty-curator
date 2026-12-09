import { describe, expect, it } from "vitest";

import { joinParts, truncate } from "./text";

describe("truncate", () => {
  it("짧으면 그대로, 공백은 하나로", () => {
    expect(truncate("  비타   토닝 토너 ", 20)).toBe("비타 토닝 토너");
  });

  it("길면 잘라서 … (전체 길이는 max)", () => {
    const result = truncate("하이드롤라이즈드히알루론산나트륨크로스폴리머", 10);
    expect(Array.from(result)).toHaveLength(10);
    expect(result.endsWith("…")).toBe(true);
  });

  it("이모지 같은 조합 문자를 반으로 자르지 않는다", () => {
    expect(truncate("🌿🌿🌿🌿", 3)).toBe("🌿🌿…");
  });
});

describe("joinParts", () => {
  it("빈 값은 빼고 · 로 잇는다", () => {
    expect(joinParts(["토너", null, "", "180ml", false, "29,900원"])).toBe("토너 · 180ml · 29,900원");
  });
});
