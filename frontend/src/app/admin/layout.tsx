import type { Metadata } from "next";
import Link from "next/link";
import { notFound, redirect } from "next/navigation";
import { Suspense, type ReactNode } from "react";

import { AdminNav, AdminNavLinks } from "@/components/admin/AdminNav";
import { Logo } from "@/components/Logo";
import { getCurrentUser } from "@/lib/api/server";
import { loginPath } from "@/lib/auth/nextPath";
import { ADMIN_PATH } from "@/lib/admin/paths";

export const metadata: Metadata = {
  title: { default: "관리자", template: "%s | pickly 관리자" },
  robots: { index: false, follow: false },
};

/**
 * 관리자 화면 (FR-ADM). 운영자가 PC에서 쓰므로 앱 화면(480px)보다 넓게 쓴다.
 * 비회원은 proxy가 로그인으로 보내고, 관리자가 아닌 회원에게는 화면이 있다는 것도 드러내지 않게 404를 보여준다.
 * API도 관리자만 받는다 (백엔드 /api/admin/** → ADMIN).
 */
export default function AdminLayout({ children }: { children: ReactNode }) {
  return (
    <div className="flex min-h-dvh flex-1 flex-col bg-surface-muted">
      <header className="border-b border-line bg-surface">
        <div className="mx-auto flex h-14 w-full max-w-6xl items-center gap-6 px-6">
          <Link
            href={ADMIN_PATH}
            className="inline-flex min-h-11 items-center gap-2 rounded-md focus-visible:outline-2 focus-visible:outline-brand"
          >
            <Logo className="text-xl" />
            <span className="rounded-xs bg-ink px-1.5 py-0.5 text-2xs font-bold text-white">관리자</span>
          </Link>
          <Suspense fallback={<AdminNavLinks pathname={null} />}>
            <AdminNav />
          </Suspense>
          <Link
            href="/"
            className="ml-auto inline-flex min-h-11 items-center rounded-md px-2 text-sm text-muted hover:text-ink focus-visible:outline-2 focus-visible:outline-brand"
          >
            서비스로 가기
          </Link>
        </div>
      </header>
      <main className="mx-auto w-full max-w-6xl flex-1 px-6 py-8">
        <Suspense fallback={<AdminSkeleton />}>
          <AdminGate>{children}</AdminGate>
        </Suspense>
      </main>
    </div>
  );
}

/** 요청마다 쿠키로 역할을 확인하므로 Suspense 안에서 부른다 (cacheComponents) */
async function AdminGate({ children }: { children: ReactNode }) {
  const user = await getCurrentUser();
  if (!user) redirect(loginPath(ADMIN_PATH));
  if (user.role !== "ADMIN") notFound();
  return children;
}

function AdminSkeleton() {
  return (
    <div role="status" aria-label="관리자 화면을 불러오는 중" className="flex flex-col gap-4">
      <div className="h-8 w-40 animate-pulse rounded-md bg-line motion-reduce:animate-none" />
      <div className="h-64 animate-pulse rounded-card bg-line motion-reduce:animate-none" />
    </div>
  );
}
