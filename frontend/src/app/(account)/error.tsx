"use client"; // 오류 화면(Error Boundary)은 클라이언트 컴포넌트여야 한다

import { RouteError, type RouteErrorProps } from "@/components/ui/RouteError";

/** 계정 관리(성분 관리·프로필 수정·탈퇴) 화면에서 난 오류. 이 그룹의 레이아웃 안쪽만 감싸 오류 화면이 떠도 화면 틀(뒤로 가기·로고)은 남는다 */
export default function GroupError(props: RouteErrorProps) {
  return <RouteError {...props} />;
}
