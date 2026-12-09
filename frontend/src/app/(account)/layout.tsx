import type { ReactNode } from "react";

import { SubPageLayout } from "@/components/layout/SubPageLayout";

/** 계정 관리 화면(회원 탈퇴 - FIX-012). 로그인해야 볼 수 있다 (/my/* 는 proxy가 비회원을 로그인 화면으로 보냄) */
export default function AccountLayout({ children }: { children: ReactNode }) {
  return <SubPageLayout>{children}</SubPageLayout>;
}
