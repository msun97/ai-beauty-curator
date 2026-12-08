import "client-only";

import { toast } from "@/lib/toast";

import { compareListApi } from "./compareListApi";
import { notAddedMessage } from "./display";
import { clearGuestCompare, readGuestCompare } from "./guestCompare";
import { mergeGuestCompare } from "./guestMerge";

/**
 * 로그인·가입 직후 부른다 (FR-CMP-01). 비회원 때 담은 비교 목록이 있으면 계정으로 옮기고, 못 담은 상품이 있으면 알린다.
 * 실패해도 로그인은 이미 끝났으니 화면 이동을 막지 않는다 (브라우저 목록은 남아 다음 로그인 때 다시 옮긴다).
 */
export async function mergeGuestCompareAfterLogin(): Promise<void> {
  const result = await mergeGuestCompare({ read: readGuestCompare, clear: clearGuestCompare, merge: compareListApi.merge });
  if (result.status === "merged") {
    const message = notAddedMessage(result.notAdded);
    if (message) toast.info(message);
  } else if (result.status === "failed") {
    toast.error("비교 목록을 계정으로 옮기지 못했어요. 다음에 로그인할 때 다시 옮길게요.");
  }
}
