import type { ReactNode } from "react";

import { SubPageLayout } from "@/components/layout/SubPageLayout";

/**
 * 이용약관·개인정보 처리방침 화면의 공통 레이아웃 (FIX-005).
 * 로그인 여부와 관계없이 누구나 볼 수 있다 (proxy 대상 아님). 하단 탭 바 없이 뒤로 가기와 로고만 둔다.
 */
export default function LegalLayout({ children }: { children: ReactNode }) {
  return <SubPageLayout>{children}</SubPageLayout>;
}
