import Link from "next/link";

import { loginPath } from "@/lib/auth/nextPath";
import type { CompatGate } from "@/lib/compat/badgeState";
import { EDIT_PATH, ONBOARDING_PATH } from "@/lib/profile/paths";

type CompatNoticeProps = {
  gate: CompatGate;
  /** 로그인·프로필 입력을 마치고 돌아올 화면 (지금 보고 있는 주소) */
  returnTo: string;
  className?: string;
};

/**
 * 궁합을 보여줄 수 없을 때의 안내 (FR-AUTH-03, FR-PRF-05).
 * 비회원 → 로그인, 프로필 없음 → 프로필 입력, 동의 철회 → 동의. 그 밖의 경우는 아무것도 그리지 않는다.
 */
export function CompatNotice({ gate, returnTo, className = "" }: CompatNoticeProps) {
  const notice =
    gate === "guest"
      ? { text: "로그인하면 내 피부와의 궁합을 함께 알려드려요.", href: loginPath(returnTo), action: "로그인하기" }
      : gate === "noProfile"
        ? {
            text: "피부 프로필을 입력하면 궁합을 알려드려요.",
            href: `${ONBOARDING_PATH}?next=${encodeURIComponent(returnTo)}`,
            action: "프로필 입력",
          }
        : gate === "noConsent"
          ? { text: "피부 정보 이용에 동의하면 궁합을 알려드려요.", href: EDIT_PATH, action: "동의하러 가기" }
          : null;
  if (!notice) return null;
  return (
    <p
      className={`flex flex-wrap items-center gap-x-2 rounded-md bg-brand-tint px-4 py-3 text-sm text-ink ${className}`}
    >
      {notice.text}
      <Link href={notice.href} className="inline-flex min-h-11 items-center font-bold text-brand underline underline-offset-2">
        {notice.action}
      </Link>
    </p>
  );
}
