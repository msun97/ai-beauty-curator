/** 비교 목록 안내 문구 (FR-CMP-01) */

import { COMPARE_MAX_ITEMS } from "./types";

export const MIXED_CATEGORY_MESSAGE = "카테고리가 다른 제품이 함께 있어요. 쓰임이 달라 단순 비교가 어려울 수 있어요.";

export const COMPARE_FULL_MESSAGE = `비교 목록에는 최대 ${COMPARE_MAX_ITEMS}개까지 담을 수 있어요. 비교 화면에서 하나를 빼고 담아 주세요.`;

/** 담기 결과를 알림 한 줄로. 카테고리가 섞였으면 그 안내가 먼저다 */
export function addedMessage(result: { status: "added" | "exists"; count: number; mixedCategory: boolean }): string {
  if (result.status === "exists") return "이미 비교 목록에 있어요.";
  const base = `비교 목록에 담았어요 (${result.count}/${COMPARE_MAX_ITEMS})`;
  return result.mixedCategory ? `${base}. ${MIXED_CATEGORY_MESSAGE}` : `${base}.`;
}

/** 담기 버튼 글자: 담았으면 비교 화면으로 가는 버튼이 된다 */
export function compareButtonLabel(inList: boolean, count: number): string {
  return inList ? `비교 보기 (${count}/${COMPARE_MAX_ITEMS})` : "비교에 담기";
}

/** 로그인 직후 옮기지 못한 상품 안내. 다 옮겼으면 null */
export function notAddedMessage(notAdded: number): string | null {
  if (notAdded === 0) return null;
  return `비교 목록에 옮기지 못한 제품이 ${notAdded}개 있어요. 목록이 가득 찼거나 지금은 볼 수 없는 제품이에요.`;
}
