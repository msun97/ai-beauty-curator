"use client";

import { useEffect, useState } from "react";

import { FormAlert } from "@/components/ui/FormAlert";
import { socialLoginErrorMessage } from "@/lib/auth/socialLogin";

/**
 * 구글 로그인 실패 안내. 백엔드가 /login?error=코드 (탈퇴 재인증은 /my/withdraw?error=코드)로 돌려보낸다.
 * 화면을 정적으로 유지하려고 주소창은 화면이 뜬 뒤 읽고, 한 번 보여준 뒤에는 주소에서 error를 지워
 * 새로고침해도 같은 안내가 다시 뜨지 않게 한다.
 */
export function SocialLoginErrorAlert({ context, className }: { context: "login" | "reauth"; className?: string }) {
  const [message, setMessage] = useState<string | null>(null);

  useEffect(() => {
    const url = new URL(window.location.href);
    const text = socialLoginErrorMessage(url.searchParams.get("error"), context);
    if (!text) return;
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 주소창은 화면이 뜬 뒤에만 읽을 수 있다
    setMessage(text);
    url.searchParams.delete("error");
    window.history.replaceState(window.history.state, "", `${url.pathname}${url.search}${url.hash}`);
  }, [context]);

  if (!message) return null;
  return (
    <div className={className}>
      <FormAlert message={message} />
    </div>
  );
}
