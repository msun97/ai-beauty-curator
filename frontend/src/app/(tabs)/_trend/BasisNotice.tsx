import { Icon } from "@/components/ui/Icon";
import { basisText } from "@/lib/trend/display";
import type { TrendBasis } from "@/lib/trend/types";

/** 순위 기준 주 안내. 지난주 순위가 아직 없으면 직전 기준임을 배너로 알린다 (NFR-REL-03) */
export function BasisNotice({ basis }: { basis: TrendBasis }) {
  const { delayed, text } = basisText(basis);
  if (!delayed) {
    return <p className="mx-screen mt-4 text-xs text-muted">{text}</p>;
  }
  return (
    <div role="status" className="mx-screen mt-4 flex gap-2.5 rounded-card bg-badge-check-bg px-4 py-3 text-sm text-badge-check">
      <Icon name="info" size={18} className="mt-0.5 shrink-0" />
      <p>{text}</p>
    </div>
  );
}
