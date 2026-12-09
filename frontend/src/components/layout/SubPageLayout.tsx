import Link from "next/link";
import type { ReactNode } from "react";

import { BackButton } from "@/components/layout/BackButton";
import { Logo } from "@/components/Logo";

/** 하단 탭 바 없이 뒤로 가기와 로고만 있는 화면의 공통 틀 (약관·처리방침, 회원 탈퇴) */
export function SubPageLayout({ children }: { children: ReactNode }) {
  return (
    <div className="mx-auto flex min-h-dvh w-full max-w-app flex-1 flex-col bg-surface">
      <header className="relative flex h-14 items-center px-screen">
        <BackButton />
        <Link
          href="/"
          className="absolute left-1/2 inline-flex min-h-11 -translate-x-1/2 items-center rounded-md px-2 focus-visible:outline-2 focus-visible:outline-brand"
        >
          <Logo className="text-xl" />
        </Link>
      </header>
      <div className="flex flex-1 flex-col pb-[calc(env(safe-area-inset-bottom)+40px)]">{children}</div>
    </div>
  );
}
