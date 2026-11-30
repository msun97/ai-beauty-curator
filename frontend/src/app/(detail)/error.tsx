"use client"; // 오류 화면(Error Boundary)은 클라이언트 컴포넌트여야 한다

import { RouteError, type RouteErrorProps } from "@/components/ui/RouteError";

/**
 * 상품·성분 상세에서 난 오류 (백엔드 장애 등). (detail)/layout.tsx 안쪽만 감싸므로
 * 오류 화면이 떠도 뒤로 가기 헤더는 그대로 남는다.
 */
export default function DetailError(props: RouteErrorProps) {
  return <RouteError {...props} />;
}
