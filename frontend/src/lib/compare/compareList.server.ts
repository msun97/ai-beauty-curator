import "server-only";

import { ApiError } from "@/lib/api/errors";
import { serverApi } from "@/lib/api/server";

import { COMPARE_ITEMS_API } from "./paths";
import type { CompareList, CompareOwner } from "./types";

/**
 * 회원의 비교 목록 (상품 상세의 담기 버튼·비교 화면).
 * 브라우저에서 부르면 비회원의 401이 "로그인 만료" 처리로 이어지므로 서버에서 미리 불러온다.
 */
export async function loadCompareOwner(): Promise<CompareOwner> {
  try {
    return { kind: "member", list: await serverApi.get<CompareList>(COMPARE_ITEMS_API) };
  } catch (e) {
    return e instanceof ApiError && e.status === 401 ? { kind: "guest" } : { kind: "unavailable" };
  }
}
