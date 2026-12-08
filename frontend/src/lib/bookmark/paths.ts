/** 북마크 관련 주소 */

export const BOOKMARKS_API = "/api/users/me/bookmarks";

/** 저장 탭 (로그인 필요) */
export const SAVED_PATH = "/saved";

export function bookmarksPagePath(page: number, size: number): string {
  return `${BOOKMARKS_API}?page=${page}&size=${size}`;
}
