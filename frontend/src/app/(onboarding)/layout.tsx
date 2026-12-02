import type { ReactNode } from "react";

/**
 * 피부 프로필 온보딩(FR-PRF-01). 단계 진행 표시와 뒤로 가기·"나중에"를 화면이 직접 그리므로 틀만 둔다.
 * 비회원도 들어올 수 있다 (FR-PRF-05: 입력한 프로필은 가입 후 저장).
 */
export default function OnboardingLayout({ children }: { children: ReactNode }) {
  return <div className="mx-auto flex min-h-dvh w-full max-w-app flex-1 flex-col bg-surface">{children}</div>;
}
