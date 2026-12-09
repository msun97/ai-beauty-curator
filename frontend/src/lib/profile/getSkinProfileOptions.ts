import "server-only";

import { cacheLife } from "next/cache";

import { API_BASE_URL } from "@/lib/api/backend";
import { toApiError } from "@/lib/api/errors";

import type { SkinProfileOptions } from "./types";

/** 피부 프로필 입력 선택지. 누구에게나 같은 기준 정보라 로그인 쿠키 없이 불러와 캐시한다 */
export async function getSkinProfileOptions(): Promise<SkinProfileOptions> {
  "use cache";
  cacheLife("hours");
  const res = await fetch(`${API_BASE_URL}/api/skin-profile/options`, { signal: AbortSignal.timeout(5_000) });
  if (!res.ok) throw await toApiError(res);
  return (await res.json()) as SkinProfileOptions;
}
