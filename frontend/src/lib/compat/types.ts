/** 궁합 배지 (백엔드 ResCompatDTO.Badge, FR-REC-01) */
export type CompatBadgeCode = "GOOD" | "CHECK" | "AVOID" | "NO_DATA";

/** ResCompatBadgesDTO.Item. 목록 카드의 배지와 핵심 이유 한 줄 */
export type CompatBadge = {
  productId: number;
  badge: { code: CompatBadgeCode; label: string };
  reason: string;
};

/** ResCompatBadgesDTO */
export type CompatBadges = { items: CompatBadge[] };
