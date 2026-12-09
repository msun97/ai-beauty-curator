import type { GuestCompareItem } from "./guestCompare";
import type { CompareMergeResult } from "./types";

export type GuestMergeDeps = {
  read: () => readonly GuestCompareItem[];
  clear: () => void;
  merge: (productIds: number[]) => Promise<CompareMergeResult>;
};

/**
 * - none: 옮길 목록이 없음
 * - merged: 옮김. notAdded는 가득 찼거나 지금은 볼 수 없어 못 담은 상품 수
 * - failed: 옮기지 못함. 브라우저 목록은 남겨 다음 로그인 때 다시 옮긴다
 */
export type GuestMergeResult = { status: "none" } | { status: "merged"; notAdded: number } | { status: "failed" };

/** 비회원 비교 목록을 계정으로 옮긴다 (FR-CMP-01). 옮기면 브라우저 목록을 비운다 */
export async function mergeGuestCompare(deps: GuestMergeDeps): Promise<GuestMergeResult> {
  const items = deps.read();
  if (items.length === 0) return { status: "none" };
  try {
    const result = await deps.merge(items.map((i) => i.productId));
    deps.clear();
    return { status: "merged", notAdded: result.notAdded.length };
  } catch {
    return { status: "failed" };
  }
}
