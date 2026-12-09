import type { CompatBadgeCode } from "@/lib/compat/types";
import type { SkinProfile } from "@/lib/profile/types";

/** 카드에 넣을 피부 정보 항목. 사용자가 고른 것만 넣는다 (FR-SHR-03) */
export type SkinInfoItem = "skinType" | "sensitive" | "concerns";

export const SKIN_INFO_ITEMS: { item: SkinInfoItem; label: string }[] = [
  { item: "skinType", label: "피부 타입" },
  { item: "sensitive", label: "민감 여부" },
  { item: "concerns", label: "피부 고민" },
];

/** 이미지로 그릴 카드 내용. 그리기(drawCard)와 나눠 두어 내용 규칙만 따로 확인한다 */
export type ShareCardContent = {
  /** 위쪽 작은 꼬리표 */
  eyebrow: string;
  /** 제목 위 보조 문구 (브랜드 등) */
  subtitle: string | null;
  title: string;
  badge: { code: CompatBadgeCode; label: string } | null;
  /** 이유 한 줄 등 본문 */
  body: string | null;
  /** 피부 정보 칩 (고른 항목만, 비어 있으면 그리지 않는다) */
  chips: string[];
  /** 카드 아래에 찍을 주소 (예: "pickly.example.com/products/3"). 배포 주소가 없으면 null */
  link: string | null;
};

/** 고른 항목만 칩으로. 순서는 피부 타입 → 민감 여부 → 피부 고민 */
export function skinChips(profile: SkinProfile | null, items: ReadonlySet<SkinInfoItem>): string[] {
  if (!profile) return [];
  const chips: string[] = [];
  if (items.has("skinType")) chips.push(profile.skinType.name);
  if (items.has("sensitive")) chips.push(profile.sensitive ? "민감한 편" : "민감하지 않은 편");
  if (items.has("concerns")) chips.push(...profile.concerns.map((concern) => concern.name));
  return chips;
}

type CompatCardInput = {
  brandName: string;
  productName: string;
  badge: { code: CompatBadgeCode; label: string };
  reason: string;
  profile: SkinProfile | null;
  items: ReadonlySet<SkinInfoItem>;
  productId: number;
  /** 서비스 주소 (호스트). 없으면 카드에 주소를 넣지 않는다 */
  siteHost: string | null;
};

/** 궁합 결과 공유 카드 (FR-SHR-03): 상품명, 궁합 배지, 이유 한 줄, 고른 피부 정보 */
export function compatCardContent({
  brandName,
  productName,
  badge,
  reason,
  profile,
  items,
  productId,
  siteHost,
}: CompatCardInput): ShareCardContent {
  return {
    eyebrow: "내 피부 궁합",
    subtitle: brandName,
    title: productName,
    badge,
    body: reason,
    chips: skinChips(profile, items),
    link: siteHost ? `${siteHost}/products/${productId}` : null,
  };
}

/** 나의 피부 프로필 카드 (FR-SHR-04): 고른 피부 정보 */
export function profileCardContent(
  profile: SkinProfile,
  items: ReadonlySet<SkinInfoItem>,
  nickname: string | null,
  siteHost: string | null = null,
): ShareCardContent {
  return {
    eyebrow: "나의 피부 프로필",
    subtitle: null,
    title: nickname ? `${nickname}님의 피부` : "내 피부는요",
    badge: null,
    body: null,
    chips: skinChips(profile, items),
    link: siteHost,
  };
}

/** 미리보기 이미지의 대체 텍스트. 화면 읽기 프로그램 사용자도 카드에 무엇이 들어갔는지 알 수 있게 내용을 모두 읽어 준다 */
export function cardAltText(content: ShareCardContent): string {
  const parts = [
    content.eyebrow,
    [content.subtitle, content.title].filter(Boolean).join(" "),
    content.badge?.label,
    content.body,
    content.chips.length > 0 ? `내 피부: ${content.chips.join(", ")}` : null,
    content.link,
  ];
  return `공유 카드 미리보기. ${parts.filter(Boolean).join(". ")}`;
}

/** 저장할 파일 이름. 파일 이름에 쓸 수 없는 글자는 뺀다 */
export function cardFileName(title: string): string {
  const safe = title.replace(/[\\/:*?"<>|\s]+/g, "_").replace(/^_+|_+$/g, "").slice(0, 40);
  return `pickly_${safe || "card"}.png`;
}
