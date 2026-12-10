"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

import { ADMIN_NAV } from "@/lib/admin/paths";

/** 관리자 상단 탭. 지금 화면은 aria-current로 알린다. 주소를 읽으므로 레이아웃에서 Suspense로 감싼다 (cacheComponents) */
export function AdminNav() {
  return <AdminNavLinks pathname={usePathname()} />;
}

/** 주소를 읽기 전(Suspense fallback)에는 pathname 없이 강조 없는 탭을 보여준다 */
export function AdminNavLinks({ pathname }: { pathname: string | null }) {
  return (
    <nav aria-label="관리자 메뉴" className="flex h-full items-stretch gap-1">
      {ADMIN_NAV.map((item) => {
        const current = pathname !== null && (pathname === item.href || pathname.startsWith(`${item.href}/`));
        return (
          <Link
            key={item.href}
            href={item.href}
            aria-current={current ? "page" : undefined}
            className={`inline-flex items-center border-b-2 px-3 text-sm font-bold focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brand ${
              current ? "border-brand text-ink-strong" : "border-transparent text-muted hover:text-ink"
            }`}
          >
            {item.label}
          </Link>
        );
      })}
    </nav>
  );
}
