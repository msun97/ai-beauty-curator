import type { ReactNode } from "react";

import { Icon } from "@/components/ui/Icon";
import { basisText } from "@/lib/trend/display";
import type { TrendBasis } from "@/lib/trend/types";

/**
 * 순위 기준 주 안내와 산정 기준 링크. 지난주 순위가 아직 없으면 직전 기준임을 배너로 알린다 (NFR-REL-03).
 * action에는 "순위 산정 기준 보기"를 넣는다 (기준을 못 불러왔으면 비워 둔다).
 */
export function BasisNotice({ basis, action }: { basis: TrendBasis; action?: ReactNode }) {
  const { delayed, text } = basisText(basis);
  return (
    <div className="mx-screen mt-3">
      {delayed && (
        <div role="status" className="mb-1 flex gap-2.5 rounded-card bg-badge-check-bg px-4 py-3 text-sm text-badge-check">
          <Icon name="info" size={18} className="mt-0.5 shrink-0" />
          <p>{text}</p>
        </div>
      )}
      <div className="flex items-center justify-between gap-2">
        {!delayed && <p className="text-xs text-muted">{text}</p>}
        <span className="ml-auto">{action}</span>
      </div>
    </div>
  );
}
