import Link from "next/link";

import { trendPagePath } from "@/lib/trend/paths";
import type { TrendTab } from "@/lib/trend/types";

const TABS: { tab: TrendTab; label: string }[] = [
  { tab: "products", label: "제품" },
  { tab: "ingredients", label: "성분" },
];

/** 제품·성분 탭 (Figma 세그먼트). 주소만 바꾸고 기록은 덮어써 뒤로 가기가 탭 사이를 오가지 않게 한다 */
export function TrendTabs({ current }: { current: TrendTab }) {
  return (
    <nav aria-label="트렌드 종류" className="mx-screen mt-6 grid grid-cols-2 gap-1 rounded-md bg-surface-muted p-1">
      {TABS.map(({ tab, label }) => {
        const selected = tab === current;
        return (
          <Link
            key={tab}
            href={trendPagePath(tab)}
            replace
            scroll={false}
            aria-current={selected ? "page" : undefined}
            className={`flex min-h-11 items-center justify-center rounded-sm text-sm focus-visible:outline-2 focus-visible:outline-brand ${
              selected ? "bg-surface font-bold text-ink shadow-soft" : "text-muted"
            }`}
          >
            {label}
          </Link>
        );
      })}
    </nav>
  );
}
