import { safeNextPath } from "./nextPath";

/**
 * 구글 로그인 (FR-AUTH-06, FIX-010, ADR-005).
 * 로그인·가입·탈퇴 재인증은 백엔드가 직접 처리하고, 프론트는 시작 주소로 이동시키고 돌아온 결과(?error=)만 보여준다.
 */

const GOOGLE_OAUTH_BASE = "/api/auth/oauth/google";

/** 구글 첫 로그인 후 약관 동의를 받는 화면 (백엔드 SocialAuthController.SIGNUP_PATH와 같게) */
export const SOCIAL_SIGNUP_PATH = "/signup/social";

/** 동의 화면에 보여줄 가입 예정 이메일 조회·가입 API */
export const SOCIAL_SIGNUP_API = `${GOOGLE_OAUTH_BASE}/signup`;

/** 비밀번호 없는 계정의 탈퇴 전 본인 확인. 성공하면 /my/withdraw?reauth=ok 로 돌아온다 */
export const GOOGLE_REAUTH_URL = `${GOOGLE_OAUTH_BASE}/reauth`;

/** "구글로 시작하기" 주소. 로그인(또는 가입) 후 돌아갈 화면을 next로 넘긴다 (홈이면 생략) */
export function googleStartUrl(next: string | null | undefined): string {
  const safe = safeNextPath(next);
  return safe === "/" ? `${GOOGLE_OAUTH_BASE}/start` : `${GOOGLE_OAUTH_BASE}/start?next=${encodeURIComponent(safe)}`;
}

/** 백엔드 SocialLoginError와 같게 둔다 */
export type SocialLoginErrorCode =
  | "CANCELLED"
  | "INVALID_STATE"
  | "PROVIDER_ERROR"
  | "EMAIL_NOT_VERIFIED"
  | "ACCOUNT_CONFLICT"
  | "NOT_LINKED"
  | "UNAVAILABLE";

const LOGIN_MESSAGES: Record<SocialLoginErrorCode, string> = {
  CANCELLED: "구글 로그인을 취소했어요.",
  INVALID_STATE: "구글 로그인 시간이 지났거나 다른 창에서 다시 시작됐어요. 다시 시도해 주세요.",
  PROVIDER_ERROR: "구글 계정을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.",
  EMAIL_NOT_VERIFIED: "구글에서 이메일 인증을 마치지 않은 계정이에요. 구글에서 이메일을 인증한 뒤 다시 시도해 주세요.",
  ACCOUNT_CONFLICT: "이 이메일로 가입된 계정에 다른 구글 계정이 이미 연결돼 있어요. 이메일과 비밀번호로 로그인해 주세요.",
  NOT_LINKED: "연결된 구글 계정을 찾지 못했어요. 다시 시도해 주세요.",
  UNAVAILABLE: "지금은 구글 로그인을 쓸 수 없어요. 이메일로 로그인해 주세요.",
};

const REAUTH_MESSAGES: Record<SocialLoginErrorCode, string> = {
  ...LOGIN_MESSAGES,
  CANCELLED: "구글 본인 확인을 취소했어요.",
  INVALID_STATE: "본인 확인 시간이 지났거나 다른 창에서 다시 시작됐어요. 다시 시도해 주세요.",
  NOT_LINKED: "이 계정에 연결된 구글 계정이 아니에요. 가입할 때 쓴 구글 계정을 선택해 주세요.",
  UNAVAILABLE: "지금은 구글 본인 확인을 쓸 수 없어요. 잠시 후 다시 시도해 주세요.",
};

const UNKNOWN_MESSAGE = "구글 계정 확인 중 문제가 생겼어요. 다시 시도해 주세요.";

/**
 * 주소의 ?error= 코드를 안내 문구로 바꾼다. 코드가 없으면 null.
 * @param context login: 로그인 화면, reauth: 탈퇴 전 본인 확인
 */
export function socialLoginErrorMessage(code: string | null | undefined, context: "login" | "reauth"): string | null {
  if (!code) return null;
  const messages = context === "login" ? LOGIN_MESSAGES : REAUTH_MESSAGES;
  return Object.hasOwn(messages, code) ? messages[code as SocialLoginErrorCode] : UNKNOWN_MESSAGE;
}
