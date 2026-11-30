"use client";

import { useId, useState } from "react";

/**
 * "다른 이름: …" (FR-ING-01, 02). 처음 몇 개만 보여주고, 많으면 "더보기"로 펼친다.
 * 펼친 뒤에는 접을 수 있고, 버튼은 aria-expanded로 상태를 알린다.
 */
export function AliasList({ shown, hidden }: { shown: string[]; hidden: string[] }) {
  const [expanded, setExpanded] = useState(false);
  const listId = useId();
  if (shown.length === 0) return null;
  const visible = expanded ? [...shown, ...hidden] : shown;
  return (
    <div className="mt-2 text-sm">
      <span className="text-muted">다른 이름 </span>
      <span id={listId} className="break-keep text-ink">
        {visible.join(", ")}
      </span>
      {hidden.length > 0 && (
        <button
          type="button"
          aria-expanded={expanded}
          aria-controls={listId}
          onClick={() => setExpanded((v) => !v)}
          className="ml-1 inline-flex min-h-11 items-center px-1 align-middle text-sm font-medium text-brand underline-offset-2 hover:underline focus-visible:outline-2 focus-visible:outline-brand"
        >
          {expanded ? "접기" : `외 ${hidden.length}개 더보기`}
        </button>
      )}
    </div>
  );
}
