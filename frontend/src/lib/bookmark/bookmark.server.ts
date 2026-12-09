import "server-only";

import { ApiError } from "@/lib/api/errors";
import { serverApi } from "@/lib/api/server";
import type { Page } from "@/lib/search/types";

import { BOOKMARKS_API, bookmarksPagePath } from "./paths";
import { BOOKMARK_PAGE_SIZE, type BookmarkedProduct, type BookmarkState, type BookmarkStatus } from "./types";

/**
 * 상품 하나의 북마크 상태 (상품 상세의 버튼, 로그인 쿠키로 서버에서).
 * 브라우저에서 부르면 비회원의 401이 "로그인 만료" 처리로 이어지므로 서버에서 미리 정한다.
 */
export async function loadBookmarkState(productId: number): Promise<BookmarkState> {
  try {
    const res = await serverApi.get<BookmarkStatus>(`${BOOKMARKS_API}/status?productIds=${productId}`);
    return { kind: "member", bookmarked: res.bookmarkedProductIds.includes(productId) };
  } catch (e) {
    return e instanceof ApiError && e.status === 401 ? { kind: "guest" } : { kind: "unavailable" };
  }
}

/** 저장 탭의 첫 페이지 (최근 저장순). 실패는 그대로 던진다 */
export function loadFirstBookmarkPage(): Promise<Page<BookmarkedProduct>> {
  return serverApi.get<Page<BookmarkedProduct>>(bookmarksPagePath(0, BOOKMARK_PAGE_SIZE));
}
