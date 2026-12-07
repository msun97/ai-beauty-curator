import type { CompatBadgeCode } from "@/lib/compat/types";

const TONE: Record<CompatBadgeCode, string> = {
  GOOD: "bg-badge-good-bg text-badge-good",
  CHECK: "bg-badge-check-bg text-badge-check",
  AVOID: "bg-badge-avoid-bg text-badge-avoid",
  NO_DATA: "bg-badge-lack-bg text-badge-lack",
};

/** 궁합 배지 4종 (잘 맞아요·확인 필요·기피 성분 포함·데이터 부족). 색과 글자를 함께 써서 색만으로 구분하지 않는다 */
export function CompatBadge({ code, label }: { code: CompatBadgeCode; label: string }) {
  return (
    <span className={`shrink-0 rounded-sm px-2 py-0.5 text-2xs font-bold ${TONE[code] ?? TONE.NO_DATA}`}>{label}</span>
  );
}
