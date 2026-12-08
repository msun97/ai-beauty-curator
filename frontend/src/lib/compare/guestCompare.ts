/**
 * 비회원 비교 목록 (FR-CMP-01). 이 기기의 브라우저(localStorage)에만 저장하고 서버로 보내지 않는다.
 * 로그인하면 계정으로 옮기고 비운다 (afterLogin.ts).
 * 담는 순간 "카테고리가 달라요"를 알리려고 상품 ID와 카테고리를 함께 둔다.
 * 저장소를 쓸 수 없는 환경(사생활 보호 모드 등)에서도 화면이 깨지지 않게 모든 접근을 try로 감싼다.
 */

import { COMPARE_MAX_ITEMS } from "./types";

export const GUEST_COMPARE_KEY = "pickly:compare-items";
const CHANGE_EVENT = "pickly:compare-items-change";

export type GuestCompareItem = { productId: number; categoryCode: string };

const EMPTY: readonly GuestCompareItem[] = Object.freeze([]);

let cachedRaw: string | null = null;
let cachedList: readonly GuestCompareItem[] = EMPTY;

/** 담은 순서대로. 같은 내용이면 같은 배열을 돌려준다 (useSyncExternalStore용) */
export function readGuestCompare(): readonly GuestCompareItem[] {
  let raw: string | null;
  try {
    raw = window.localStorage.getItem(GUEST_COMPARE_KEY);
  } catch {
    return EMPTY;
  }
  if (raw === cachedRaw) return cachedList;
  cachedRaw = raw;
  cachedList = parse(raw);
  return cachedList;
}

function parse(raw: string | null): readonly GuestCompareItem[] {
  if (!raw) return EMPTY;
  try {
    const value: unknown = JSON.parse(raw);
    if (!Array.isArray(value)) return EMPTY;
    const seen = new Set<number>();
    const items: GuestCompareItem[] = [];
    for (const v of value) {
      if (typeof v !== "object" || v === null) continue;
      const { productId, categoryCode } = v as Record<string, unknown>;
      if (!Number.isSafeInteger(productId) || (productId as number) <= 0 || typeof categoryCode !== "string") continue;
      if (seen.has(productId as number)) continue;
      seen.add(productId as number);
      items.push({ productId: productId as number, categoryCode });
    }
    return items.slice(0, COMPARE_MAX_ITEMS);
  } catch {
    return EMPTY;
  }
}

function write(list: readonly GuestCompareItem[]) {
  try {
    if (list.length === 0) window.localStorage.removeItem(GUEST_COMPARE_KEY);
    else window.localStorage.setItem(GUEST_COMPARE_KEY, JSON.stringify(list));
  } catch {
    // 저장할 수 없으면 조용히 넘어간다
  }
  window.dispatchEvent(new Event(CHANGE_EVENT));
}

/** 담기 결과. added·exists는 담은 뒤(또는 그대로인) 목록에 카테고리가 섞였는지 함께 알려준다 */
export type AddResult =
  | { status: "added"; count: number; mixedCategory: boolean }
  | { status: "exists"; count: number; mixedCategory: boolean }
  | { status: "full" };

/** 카테고리가 다른 상품이 섞여 있는지 */
export function isMixedCategory(categoryCodes: readonly string[]): boolean {
  return new Set(categoryCodes).size > 1;
}

/** 맨 뒤에 담는다. 이미 있으면 그대로, 가득 찼으면 담지 않는다 */
export function addGuestCompare(item: GuestCompareItem): AddResult {
  const list = readGuestCompare();
  const mixed = (items: readonly GuestCompareItem[]) => isMixedCategory(items.map((i) => i.categoryCode));
  if (list.some((i) => i.productId === item.productId)) {
    return { status: "exists", count: list.length, mixedCategory: mixed(list) };
  }
  if (list.length >= COMPARE_MAX_ITEMS) return { status: "full" };
  const next = [...list, item];
  write(next);
  return { status: "added", count: next.length, mixedCategory: mixed(next) };
}

/** 뺀다. 없어도 그대로 */
export function removeGuestCompare(productIds: readonly number[]) {
  const list = readGuestCompare();
  const next = list.filter((i) => !productIds.includes(i.productId));
  if (next.length !== list.length) write(next);
}

export function clearGuestCompare() {
  write([]);
}

/** 바뀔 때 알림 (같은 탭은 CHANGE_EVENT, 다른 탭은 storage 이벤트) */
export function subscribeGuestCompare(listener: () => void): () => void {
  const onStorage = (e: StorageEvent) => {
    if (e.key === null || e.key === GUEST_COMPARE_KEY) listener();
  };
  window.addEventListener(CHANGE_EVENT, listener);
  window.addEventListener("storage", onStorage);
  return () => {
    window.removeEventListener(CHANGE_EVENT, listener);
    window.removeEventListener("storage", onStorage);
  };
}

/** 서버에서 그릴 때는 저장소가 없으니 빈 목록 */
export function serverGuestCompare(): readonly GuestCompareItem[] {
  return EMPTY;
}
