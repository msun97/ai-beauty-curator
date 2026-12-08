"use client"; // 오류 화면(Error Boundary)은 클라이언트 컴포넌트여야 한다

import { RouteError, type RouteErrorProps } from "@/components/ui/RouteError";

/**
 * 그룹별 오류 화면이 받지 못한 오류 (루트 레이아웃 바로 아래). 그룹 레이아웃 밖이라 화면 틀이 없으니
 * 404 화면처럼 앱 폭으로 가운데 맞춘다.
 */
export default function Error(props: RouteErrorProps) {
  return (
    <div className="mx-auto flex min-h-dvh w-full max-w-app flex-1 flex-col bg-surface">
      <RouteError {...props} />
    </div>
  );
}
