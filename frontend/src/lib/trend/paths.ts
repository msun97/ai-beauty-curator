import type { TrendTab } from "./types";

/** 순위 목록 한 번에 불러올 개수. 상품 첫 페이지 앞 10개가 급상승 TOP 10이다 */
export const TREND_PAGE_SIZE = 20;
export const TREND_TOP_COUNT = 10;

/** 순위 목록 API 주소 (서버·브라우저 공용). 둘째 페이지부터는 첫 응답의 snapshotId를 넘긴다 */
export function trendApiPath(tab: TrendTab, page: number, snapshotId?: number): string {
  const query = new URLSearchParams({ page: String(page), size: String(TREND_PAGE_SIZE) });
  if (snapshotId !== undefined) query.set("snapshotId", String(snapshotId));
  return `/api/trends/${tab}?${query.toString()}`;
}

/** 주소의 탭 값. 성분 탭이 아니면 상품 탭 */
export function parseTrendTab(raw: string | string[] | undefined): TrendTab {
  const value = Array.isArray(raw) ? raw[0] : raw;
  return value === "ingredients" ? "ingredients" : "products";
}

/** 홈 화면 주소. 기본인 상품 탭은 "/" */
export function trendPagePath(tab: TrendTab): string {
  return tab === "ingredients" ? "/?tab=ingredients" : "/";
}
