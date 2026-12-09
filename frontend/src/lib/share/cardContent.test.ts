import { describe, expect, it } from "vitest";

import { cardAltText, cardFileName, compatCardContent, profileCardContent, skinChips, type SkinInfoItem } from "./cardContent";
import type { SkinProfile } from "@/lib/profile/types";

const profile: SkinProfile = {
  skinType: { code: "DRY", name: "건성" },
  sensitive: true,
  concerns: [
    { code: "DRYNESS", name: "건조" },
    { code: "REDNESS", name: "붉은기" },
  ],
  budgetMin: 10000,
  budgetMax: 30000,
  interestCategories: [],
  updatedAt: "2026-12-01T00:00:00Z",
};

const items = (...list: SkinInfoItem[]) => new Set<SkinInfoItem>(list);

describe("skinChips", () => {
  it("아무것도 고르지 않으면 피부 정보를 넣지 않는다", () => {
    expect(skinChips(profile, items())).toEqual([]);
  });

  it("고른 항목만 피부 타입 → 민감 여부 → 고민 순서로 넣는다 (예산·관심 카테고리는 넣지 않음)", () => {
    expect(skinChips(profile, items("concerns", "skinType"))).toEqual(["건성", "건조", "붉은기"]);
    expect(skinChips(profile, items("sensitive"))).toEqual(["민감한 편"]);
    expect(skinChips({ ...profile, sensitive: false }, items("sensitive"))).toEqual(["민감하지 않은 편"]);
  });

  it("프로필이 없으면 비어 있다", () => {
    expect(skinChips(null, items("skinType"))).toEqual([]);
  });
});

describe("compatCardContent", () => {
  it("상품명·브랜드·배지·이유 한 줄과 고른 피부 정보", () => {
    const content = compatCardContent({
      brandName: "브랜드",
      productName: "수분 세럼",
      badge: { code: "GOOD", label: "잘 맞아요" },
      reason: "건조 고민에 맞는 성분이 들어 있어요",
      profile,
      items: items("skinType"),
      productId: 3,
      siteHost: "pickly.example.com",
    });
    expect(content).toEqual({
      eyebrow: "내 피부 궁합",
      subtitle: "브랜드",
      title: "수분 세럼",
      badge: { code: "GOOD", label: "잘 맞아요" },
      body: "건조 고민에 맞는 성분이 들어 있어요",
      chips: ["건성"],
      link: "pickly.example.com/products/3",
    });
  });

  it("배포 주소가 없으면 주소를 넣지 않는다", () => {
    const content = compatCardContent({
      brandName: "브랜드",
      productName: "수분 세럼",
      badge: { code: "GOOD", label: "잘 맞아요" },
      reason: "이유",
      profile: null,
      items: items(),
      productId: 3,
      siteHost: null,
    });
    expect(content.link).toBeNull();
  });
});

describe("profileCardContent", () => {
  it("닉네임이 있으면 제목에 넣고, 배지·본문은 없다", () => {
    const content = profileCardContent(profile, items("skinType", "concerns"), "하린");
    expect(content.title).toBe("하린님의 피부");
    expect(content.badge).toBeNull();
    expect(content.chips).toEqual(["건성", "건조", "붉은기"]);
    expect(profileCardContent(profile, items(), null).title).toBe("내 피부는요");
  });

  it("프로필 카드의 주소는 서비스 주소만", () => {
    expect(profileCardContent(profile, items(), null, "pickly.example.com").link).toBe("pickly.example.com");
    expect(profileCardContent(profile, items(), null).link).toBeNull();
  });
});

describe("cardFileName", () => {
  it("파일 이름에 못 쓰는 글자와 공백을 _로 바꾼다", () => {
    expect(cardFileName('수분 세럼 50ml/리필?')).toBe("pickly_수분_세럼_50ml_리필.png");
    expect(cardFileName("  ")).toBe("pickly_card.png");
  });
});

describe("cardAltText", () => {
  it("카드에 들어간 내용을 모두 읽어 준다", () => {
    expect(
      cardAltText({
        eyebrow: "내 피부 궁합",
        subtitle: "브랜드",
        title: "수분 세럼",
        badge: { code: "GOOD", label: "잘 맞아요" },
        body: "건조 고민에 맞아요",
        chips: ["건성", "건조"],
        link: "pickly.example.com/products/3",
      }),
    ).toBe(
      "공유 카드 미리보기. 내 피부 궁합. 브랜드 수분 세럼. 잘 맞아요. 건조 고민에 맞아요. 내 피부: 건성, 건조. pickly.example.com/products/3",
    );
  });

  it("없는 항목은 건너뛴다", () => {
    expect(
      cardAltText({ eyebrow: "나의 피부 프로필", subtitle: null, title: "내 피부는요", badge: null, body: null, chips: [], link: null }),
    ).toBe("공유 카드 미리보기. 나의 피부 프로필. 내 피부는요");
  });
});
