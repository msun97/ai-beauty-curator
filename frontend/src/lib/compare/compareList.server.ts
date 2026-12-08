import "server-only";

import { ApiError } from "@/lib/api/errors";
import { serverApi } from "@/lib/api/server";

import { COMPARE_ITEMS_API } from "./paths";
import type { CompareList } from "./types";

/**
 * 비교 목록을 어디에 둘지.
 * - member: 회원. 계정 목록을 쓴다
 * - guest: 비회원·로그인 만료. 브라우저 목록을 쓴다
 * - unavailable: 회원 목록을 불러오지 못함. 브라우저에 잘못 담지 않게 담기를 막는다
 */
export type CompareOwner = { kind: "member"; list: CompareList } | { kind: "guest" } | { kind: "unavailable" };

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
