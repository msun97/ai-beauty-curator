import "client-only";

import { clientApi } from "@/lib/api/client";
import type { Page } from "@/lib/search/types";

import { BOOKMARKS_API, bookmarksPagePath } from "./paths";
import { BOOKMARK_PAGE_SIZE, type Bookmark, type BookmarkedProduct } from "./types";

/**
 * 북마크 (FR-SHR-01, 로그인 필요). 비회원이 부르면 401이 로그인 만료 처리로 이어지므로,
 * 서버에서 회원임을 확인한 화면에서만 부른다.
 */
export const bookmarkApi = {
  /** 추가. 이미 있으면 그대로. 없거나 숨긴 상품이면 404 (ApiError) */
  add: (productId: number) => clientApi.put<Bookmark>(`${BOOKMARKS_API}/${productId}`),

  /** 해제. 없어도 성공 */
  remove: (productId: number) => clientApi.delete<void>(`${BOOKMARKS_API}/${productId}`),

  /** 최근 저장순 */
  page: (page: number) => clientApi.get<Page<BookmarkedProduct>>(bookmarksPagePath(page, BOOKMARK_PAGE_SIZE)),
};
