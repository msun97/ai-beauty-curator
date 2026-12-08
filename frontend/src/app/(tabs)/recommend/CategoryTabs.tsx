import Link from "next/link";

import { recommendPath } from "@/lib/recommend/paths";

type CategoryTabsProps = {
  categories: { code: string; name: string }[];
  /** 지금 카테고리. 전체면 null */
  current: string | null;
};

/**
 * 카테고리별 추천 (FR-REC-03). 가로로 넘기는 칩 모양 링크.
 * 주소만 바꾸고 기록은 덮어써 뒤로 가기가 카테고리 사이를 오가지 않게 한다.
 */
export function CategoryTabs({ categories, current }: CategoryTabsProps) {
  const tabs = [{ code: null, name: "전체" }, ...categories];
  return (
    <nav
      aria-label="추천 카테고리"
      className="mt-5 overflow-x-auto [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
    >
      <ul className="flex w-max gap-2 px-screen">
        {tabs.map(({ code, name }) => {
          const selected = code === current;
          return (
            <li key={code ?? "ALL"}>
              <Link
                href={recommendPath(code)}
                replace
                scroll={false}
                aria-current={selected ? "page" : undefined}
                className={`inline-flex min-h-11 items-center rounded-full border px-3.5 text-sm transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand ${
                  selected
                    ? "border-brand bg-brand-light font-medium text-brand-dark"
                    : "border-line-strong bg-surface text-ink hover:bg-surface-muted"
                }`}
              >
                {name}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
