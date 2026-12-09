import { describe, expect, it } from "vitest";

import { ALIAS_PREVIEW_COUNT, splitAliases } from "./display";

describe("splitAliases (다른 이름 접기)", () => {
  it("표준명·영문명과 같은 이름과 중복은 빼고(대소문자·띄어쓰기 무시) 순서는 유지", () => {
    expect(
      splitAliases(
        ["Niacinamide", "비타민B3", "비타민 B3", "니코틴아마이드", " "],
        ["나이아신아마이드", "niacinamide"],
      ),
    ).toEqual({ shown: ["비타민B3", "니코틴아마이드"], hidden: [] });
  });

  it(`처음 ${ALIAS_PREVIEW_COUNT}개만 보여주고 나머지는 접어 둔다`, () => {
    const aliases = Array.from({ length: 8 }, (_, i) => `이름${i + 1}`);
    const { shown, hidden } = splitAliases(aliases, [null]);
    expect(shown).toHaveLength(ALIAS_PREVIEW_COUNT);
    expect(hidden).toEqual(["이름6", "이름7", "이름8"]);
  });
});
