"use client";

import { buttonClassName } from "@/components/ui/Button";
import { googleStartUrl } from "@/lib/auth/socialLogin";

/** 구글 로그인 버튼에 쓰는 구글 "G" 로고 (Google 로그인 브랜드 가이드의 표준 로고) */
export function GoogleLogo({ size = 18 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 48 48" aria-hidden="true" focusable="false">
      <path
        fill="#EA4335"
        d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z"
      />
      <path
        fill="#4285F4"
        d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z"
      />
      <path
        fill="#FBBC05"
        d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z"
      />
      <path
        fill="#34A853"
        d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z"
      />
    </svg>
  );
}

/**
 * "구글로 시작하기" (FR-AUTH-06). 백엔드 시작 주소로 이동한다.
 * 처음이면 구글 확인 뒤 약관 동의 화면(/signup/social)으로, 이미 가입했으면 바로 로그인된다.
 * 돌아갈 화면(?next=)은 누르는 순간 주소창에서 읽는다 (화면을 정적으로 유지하기 위해 useSearchParams를 쓰지 않음).
 */
export function GoogleLoginButton({ label = "구글로 시작하기" }: { label?: string }) {
  return (
    <button
      type="button"
      onClick={() => {
        window.location.href = googleStartUrl(new URLSearchParams(window.location.search).get("next"));
      }}
      className={buttonClassName("secondary", "w-full gap-2")}
    >
      <GoogleLogo />
      {label}
    </button>
  );
}

/** 이메일 폼과 구글 버튼 사이 구분선 */
export function AuthDivider({ label = "또는" }: { label?: string }) {
  return (
    <div className="my-6 flex items-center gap-3 text-xs text-muted" role="separator" aria-label={label}>
      <span aria-hidden="true" className="h-px flex-1 bg-line-strong" />
      <span aria-hidden="true">{label}</span>
      <span aria-hidden="true" className="h-px flex-1 bg-line-strong" />
    </div>
  );
}
