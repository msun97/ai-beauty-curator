import "client-only";

import { ApiError, clientApi } from "@/lib/api/client";

import { COMPARE_ITEMS_API } from "./paths";
import type { CompareList, CompareMergeResult } from "./types";

/** 담기 결과. full(이미 3개)은 오류가 아니라 화면이 안내할 상태라 따로 돌려준다 */
export type MemberAddResult = { status: "ok"; list: CompareList } | { status: "full"; message: string };

/**
 * 회원의 비교 목록 (FR-CMP-01, 로그인 필요). 비회원이 부르면 401이 로그인 만료 처리로 이어지므로,
 * 서버에서 회원 목록을 불러온 화면에서만 부른다.
 */
export const compareListApi = {
  list: () => clientApi.get<CompareList>(COMPARE_ITEMS_API),

  /** 담기. 이미 있으면 그대로. 없거나 숨긴 상품(404) 등 그 밖의 실패는 ApiError로 던진다 */
  add: async (productId: number): Promise<MemberAddResult> => {
    try {
      return { status: "ok", list: await clientApi.put<CompareList>(`${COMPARE_ITEMS_API}/${productId}`) };
    } catch (e) {
      if (e instanceof ApiError && e.code === "COMPARE_LIMIT_EXCEEDED") return { status: "full", message: e.message };
      throw e;
    }
  },

  /** 빼기. 없어도 성공 */
  remove: (productId: number) => clientApi.delete<void>(`${COMPARE_ITEMS_API}/${productId}`),

  /** 로그인 직후 비회원 목록 옮기기 (담은 순서대로). 계정 목록이 먼저이고 남은 자리만 채운다 */
  merge: (productIds: number[]) => clientApi.post<CompareMergeResult>(`${COMPARE_ITEMS_API}/merge`, { productIds }),
};
