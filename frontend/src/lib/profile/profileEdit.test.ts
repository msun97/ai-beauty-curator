import { describe, expect, it } from "vitest";

import { editDraftOf, isDirty, sectionOfField } from "./profileEdit";
import type { SkinProfile } from "./types";

const PROFILE: SkinProfile = {
  skinType: { code: "COMBINATION", name: "복합성" },
  sensitive: false,
  concerns: [
    { code: "PORE", name: "모공" },
    { code: "SEBUM", name: "유분" },
  ],
  budgetMin: null,
  budgetMax: 50_000,
  interestCategories: [{ code: "TONER", name: "토너" }],
  updatedAt: "2026-12-01T00:00:00Z",
};

describe("profileEdit", () => {
  it("저장된 프로필 그대로면 바뀐 게 없다 (목록 순서만 다른 것도)", () => {
    const draft = editDraftOf(PROFILE);
    expect(isDirty(PROFILE, draft)).toBe(false);
    expect(isDirty(PROFILE, { ...draft, concerns: ["SEBUM", "PORE"] })).toBe(false);
  });

  it("항목 하나라도 바뀌면 바뀐 것", () => {
    const draft = editDraftOf(PROFILE);
    expect(isDirty(PROFILE, { ...draft, skinType: "OILY" })).toBe(true);
    expect(isDirty(PROFILE, { ...draft, sensitive: true })).toBe(true);
    expect(isDirty(PROFILE, { ...draft, concerns: ["PORE"] })).toBe(true);
    expect(isDirty(PROFILE, { ...draft, budgetMax: 30_000 })).toBe(true);
    expect(isDirty(PROFILE, { ...draft, interestCategories: [] })).toBe(true);
  });

  it("기피 성분은 수정 화면에서 다루지 않아 비교하지 않는다", () => {
    expect(isDirty(PROFILE, { ...editDraftOf(PROFILE), avoided: [{ id: 1, name: "에탄올" }] })).toBe(false);
  });

  it("입력 오류 필드가 속한 섹션", () => {
    expect(sectionOfField("sensitive")).toBe("skin-type");
    expect(sectionOfField("concerns[0]")).toBe("concerns");
    expect(sectionOfField("budgetMax")).toBe("budget");
    expect(sectionOfField("interestCategories")).toBe("categories");
    expect(sectionOfField("nickname")).toBeNull();
  });
});
