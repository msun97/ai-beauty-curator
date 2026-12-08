import "server-only";

import { redirect } from "next/navigation";

import { ApiError } from "@/lib/api/errors";

import { loginPath } from "./nextPath";

/**
 * 로그인해야 보는 화면의 서버 조회 실패 처리: 401이면 로그인 화면으로 보내고(마치면 returnTo로 돌아온다),
 * 그 밖의 실패는 그대로 던져 오류 화면이 받게 한다.
 * proxy는 쿠키의 만료 시각만 보므로, 만료 전에 무효가 된 토큰(로그아웃·재발급 등)은 여기서 처음 걸린다.
 *
 * @example const preferences = await serverApi.get(...).catch(loginOnUnauthorized("/my/ingredients"));
 */
export function loginOnUnauthorized(returnTo: string): (error: unknown) => never {
  return (error) => {
    if (error instanceof ApiError && error.status === 401) redirect(loginPath(returnTo));
    throw error;
  };
}
