import type { Metadata } from "next";

import { AuthScreen } from "@/components/auth/AuthScreen";
import { PendingProfileNotice } from "@/components/profile/PendingProfileNotice";

import { SocialSignupForm } from "./SocialSignupForm";

export const metadata: Metadata = { title: "구글로 가입하기" };

/**
 * 구글 첫 로그인 후 가입 (FR-AUTH-06, FIX-010).
 * 백엔드가 구글 확인을 마치고 가입 티켓 쿠키(10분)와 함께 이 화면으로 보낸다. 동의하기 전에는 회원을 만들지 않는다.
 */
export default function SocialSignupPage() {
  return (
    <AuthScreen title="구글로 가입하기" description="약관에 동의하면 가입이 끝나요.">
      <PendingProfileNotice />
      <SocialSignupForm />
    </AuthScreen>
  );
}
