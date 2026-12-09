import "server-only";

import { ApiError } from "@/lib/api/errors";
import { serverApi } from "@/lib/api/server";

import { SKIN_PROFILE_NOT_FOUND, type SkinProfile } from "./types";

/** 로그인한 회원의 피부 프로필. 아직 입력하지 않았으면 null */
export async function getMySkinProfile(): Promise<SkinProfile | null> {
  try {
    return await serverApi.get<SkinProfile>("/api/users/me/skin-profile");
  } catch (e) {
    if (e instanceof ApiError && e.code === SKIN_PROFILE_NOT_FOUND) return null;
    throw e;
  }
}
