import { rankMove } from "@/lib/trend/display";
import type { TrendRank } from "@/lib/trend/types";

const TONE = {
  UP: "text-brand",
  DOWN: "text-muted",
  NEW: "text-brand-dark font-display",
  SAME: "text-muted",
} as const;

/** 지난주 대비 순위 변동 (▲12 · ▼1 · NEW · –). 화면 읽기 프로그램에는 문장으로 읽힌다 */
export function RankMoveMark({ rank, className = "" }: { rank: TrendRank; className?: string }) {
  const move = rankMove(rank);
  return (
    <span className={`text-xs font-bold ${TONE[move.change]} ${className}`}>
      <span aria-hidden="true">{move.text}</span>
      <span className="sr-only">{move.label}</span>
    </span>
  );
}
