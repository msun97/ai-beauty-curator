import type { ReactNode } from "react";

import { Icon } from "@/components/ui/Icon";
import { exclusionMessages } from "@/lib/recommend/display";
import type { RecommendationExclusion } from "@/lib/recommend/types";

/**
 * 추천에서 뺀 상품 수와 이유 (FR-REC-04). 예: "기피 성분이 포함된 제품 8개를 제외했어요".
 * 뺀 상품이 없으면 그리지 않는다. action에는 "관심 없어요" 관리 같은 버튼을 둔다.
 */
export function ExclusionNotice({ exclusion, action }: { exclusion: RecommendationExclusion; action?: ReactNode }) {
  const messages = exclusionMessages(exclusion);
  if (messages.length === 0) return null;
  return (
    <section aria-label="추천에서 제외한 제품" className="mx-screen mt-4 rounded-md bg-surface-muted px-4 py-3">
      <div className="flex items-start gap-2">
        <Icon name="sliders" size={16} className="mt-0.5 shrink-0 text-muted" />
        <ul className="flex flex-1 flex-col gap-1 text-sm text-ink">
          {messages.map((message) => (
            <li key={message}>{message}</li>
          ))}
        </ul>
      </div>
      {action && <div className="mt-2 flex justify-end">{action}</div>}
    </section>
  );
}
