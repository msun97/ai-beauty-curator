"use client";

import Link from "next/link";

import { Icon } from "@/components/ui/Icon";
import { comparePath } from "@/lib/compare/paths";
import { COMPARE_MAX_ITEMS, type CompareOwner } from "@/lib/compare/types";
import { useCompareList } from "@/lib/compare/useCompareList";

/** 비교 중인 제품으로 가는 줄 (FR-CMP-01). 담은 제품이 없으면 그리지 않는다 */
export function CompareShortcut({ owner }: { owner: CompareOwner }) {
  const { ids } = useCompareList(owner);
  if (ids.length === 0) return null;
  return (
    <Link
      href={comparePath(ids)}
      className="mt-6 flex items-center gap-3 rounded-card bg-brand-tint px-4 py-3.5 text-sm transition-colors hover:bg-brand-light focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
    >
      <Icon name="columns" size={20} className="shrink-0 text-brand" />
      <span className="flex-1 text-ink">
        비교 중인 제품{" "}
        <b className="font-bold text-brand">
          {ids.length}/{COMPARE_MAX_ITEMS}
        </b>
      </span>
      <span className="font-bold text-brand">비교 보기</span>
      <Icon name="chevronRight" size={16} className="shrink-0 text-brand" />
    </Link>
  );
}
