/** 비교 관련 주소 */

export const COMPARE_ITEMS_API = "/api/users/me/compare-items";

/** 비교 화면. 상품 ID를 담은 순서(열 순서)대로 넣는다. 없으면 담은 목록에서 고른다 */
export function comparePath(productIds: readonly number[] = []): string {
  return productIds.length === 0 ? "/compare" : `/compare?ids=${productIds.join(",")}`;
}

/** 비교 화면 주소의 ids를 읽는다. 양의 정수만, 중복 없이, 최대 개수까지. 하나도 없으면 빈 목록 */
export function parseCompareIds(raw: string | string[] | undefined, max: number): number[] {
  const value = Array.isArray(raw) ? raw[0] : raw;
  if (!value) return [];
  const ids: number[] = [];
  for (const part of value.split(",")) {
    const text = part.trim();
    if (!/^\d{1,15}$/.test(text)) continue;
    const id = Number(text);
    if (id <= 0 || ids.includes(id)) continue;
    ids.push(id);
    if (ids.length === max) break;
  }
  return ids;
}
