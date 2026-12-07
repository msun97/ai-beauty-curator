import type { CompatBadge as CompatBadgeData, CompatBadgeCode } from "@/lib/compat/types";

const TONE: Record<CompatBadgeCode, string> = {
  GOOD: "bg-badge-good-bg text-badge-good",
  CHECK: "bg-badge-check-bg text-badge-check",
  AVOID: "bg-badge-avoid-bg text-badge-avoid",
  NO_DATA: "bg-badge-lack-bg text-badge-lack",
};

type CompatBadgeProps = {
  code: CompatBadgeCode;
  label: string;
  /** 상품 상세·궁합 상세의 큰 배지 */
  large?: boolean;
};

/** 궁합 배지 4종 (잘 맞아요·확인 필요·기피 성분 포함·데이터 부족). 색과 글자를 함께 써서 색만으로 구분하지 않는다 */
export function CompatBadge({ code, label, large = false }: CompatBadgeProps) {
  const size = large ? "px-2.5 py-1 text-xs" : "px-2 py-0.5 text-2xs";
  return <span className={`shrink-0 rounded-sm font-bold ${size} ${TONE[code] ?? TONE.NO_DATA}`}>{label}</span>;
}

/**
 * 제품 카드에 붙이는 배지와 이유 한 줄 (ProductCard의 badge·note 자리). 배지가 없으면 둘 다 비운다.
 * 이유는 "궁합:" 이라고 화면 읽기 프로그램에 알려 순위 근거 등 다른 줄과 구분한다.
 */
export function compatCardParts(badge: CompatBadgeData | undefined) {
  if (!badge) return { badge: undefined, reason: undefined };
  return {
    badge: <CompatBadge code={badge.badge.code} label={badge.badge.label} />,
    reason: (
      <p className="line-clamp-1 text-xs text-ink">
        <span className="sr-only">궁합 이유: </span>
        {badge.reason}
      </p>
    ),
  };
}
