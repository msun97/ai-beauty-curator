import type { ReactNode } from "react";

import { SubPageLayout } from "@/components/layout/SubPageLayout";

/** 상품·성분 상세와 제품 비교 화면. 시안처럼 하단 탭 없이 뒤로 가기와 로고만 둔다. 비회원도 볼 수 있다 */
export default function DetailLayout({ children }: { children: ReactNode }) {
  return <SubPageLayout>{children}</SubPageLayout>;
}
