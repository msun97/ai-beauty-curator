import { describe, expect, it } from "vitest";

import { ingredientDescription, productDescription } from "./describe";

const ingredient = (n: number) =>
  Array.from({ length: n }, (_, i) => ({ order: i + 1, rawName: `성분${i}`, ingredientId: i + 1, standardName: null }));

describe("productDescription", () => {
  it("카테고리·용량·가격과 전성분 수", () => {
    expect(
      productDescription({
        category: { code: "TONER", name: "토너" },
        volume: "180ml",
        price: 29900,
        ingredients: ingredient(67),
      }),
    ).toBe("토너 · 180ml · 29,900원 | 전성분 67개와 내 피부 궁합을 pickly에서 확인해 보세요");
  });

  it("용량·가격이 없으면 빼고, 전성분이 없으면 다른 안내", () => {
    expect(
      productDescription({ category: { code: "CREAM", name: "크림" }, volume: null, price: null, ingredients: [] }),
    ).toBe("크림 | pickly에서 성분 정보와 내 피부 궁합을 확인해 보세요");
  });
});

describe("ingredientDescription", () => {
  it("영문명·다른 이름(표준명·영문명과 같은 이름 제외, 최대 3개)과 포함 제품 수", () => {
    expect(
      ingredientDescription({
        standardName: "정제수",
        inciName: "Water",
        aliases: ["Aqua", "water", "정제 수", "물", "증류수"],
        productCount: 29,
      }),
    ).toBe("Water · 다른 이름 Aqua, 물, 증류수 | 이 성분이 들어간 제품 29개를 pickly에서 확인해 보세요");
  });

  it("정보가 없으면 안내만", () => {
    expect(ingredientDescription({ standardName: "가공소금", inciName: null, aliases: [], productCount: 0 })).toBe(
      "성분의 일반적 특성을 pickly에서 확인해 보세요",
    );
  });
});
