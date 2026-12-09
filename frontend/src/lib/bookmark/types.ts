/** 북마크가 쓰는 백엔드 응답 타입 (FR-SHR-01). 백엔드 DTO와 같은 모양으로 둔다 */

import type { ProductCard } from "@/lib/search/types";

/** ResBookmarkDTO. createdAt은 처음 북마크한 시각 (다시 추가해도 그대로) */
export type Bookmark = { productId: number; createdAt: string };

/** ResBookmarkProductDTO. 북마크 목록의 한 줄 */
export type BookmarkedProduct = { product: ProductCard; createdAt: string };

/** ResBookmarkStatusDTO. 물어본 상품 중 북마크한 상품 (물어본 순서대로) */
export type BookmarkStatus = { bookmarkedProductIds: number[] };

/**
 * 상품 하나의 북마크 상태 (상품 상세의 버튼).
 * - member: 회원. bookmarked가 처음 상태
 * - guest: 비회원·로그인 만료. 누르면 로그인으로 보낸다
 * - unavailable: 상태를 불러오지 못함. 버튼을 숨긴다
 */
export type BookmarkState = { kind: "member"; bookmarked: boolean } | { kind: "guest" } | { kind: "unavailable" };

/** 한 페이지 크기 (백엔드 기본값과 같다) */
export const BOOKMARK_PAGE_SIZE = 20;
