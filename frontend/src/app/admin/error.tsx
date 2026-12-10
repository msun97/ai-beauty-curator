"use client"; // 오류 화면(Error Boundary)은 클라이언트 컴포넌트여야 한다

import { RouteError, type RouteErrorProps } from "@/components/ui/RouteError";

/** 관리자 화면에서 난 오류. 상단 탭은 남는다 */
export default function AdminError(props: RouteErrorProps) {
  return <RouteError {...props} />;
}
