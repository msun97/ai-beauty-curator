/** 북마크 안내 문구와 표시 (FR-SHR-01) */

export const BOOKMARK_ADDED_MESSAGE = "저장했어요. 저장 탭에서 모아 볼 수 있어요.";
export const BOOKMARK_REMOVED_MESSAGE = "저장을 해제했어요.";
export const BOOKMARK_LOGIN_MESSAGE = "제품 저장은 로그인하면 할 수 있어요.";

/** 북마크 버튼의 이름 (화면 읽기 프로그램용). 눌렀을 때 일어날 일을 말한다 */
export function bookmarkButtonLabel(bookmarked: boolean): string {
  return bookmarked ? "저장 해제" : "저장하기";
}

const DATE = new Intl.DateTimeFormat("ko-KR", { timeZone: "Asia/Seoul", year: "numeric", month: "long", day: "numeric" });

/** 저장한 날 (한국 시간). "2026년 12월 8일 저장". 값이 이상하면 null */
export function savedOnLabel(createdAt: string | undefined): string | null {
  if (!createdAt) return null;
  const date = new Date(createdAt);
  if (Number.isNaN(date.getTime())) return null;
  return `${DATE.format(date)} 저장`;
}
