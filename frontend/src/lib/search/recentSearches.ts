/**
 * 최근 검색어 (FR-SRC-04). 이 기기의 브라우저(localStorage)에만 저장하고 서버로 보내지 않는다.
 * 저장소를 쓸 수 없는 환경(사생활 보호 모드 등)에서도 화면이 깨지지 않게 모든 접근을 try로 감싼다.
 */

export const RECENT_SEARCHES_KEY = "pickly:recent-searches";
export const RECENT_SEARCHES_MAX = 10;
const CHANGE_EVENT = "pickly:recent-searches-change";
const EMPTY: readonly string[] = Object.freeze([]);

let cachedRaw: string | null = null;
let cachedList: readonly string[] = EMPTY;

/** 저장된 목록 (최근 것이 먼저). 같은 내용이면 같은 배열을 돌려준다 (useSyncExternalStore용) */
export function readRecentSearches(): readonly string[] {
  let raw: string | null;
  try {
    raw = window.localStorage.getItem(RECENT_SEARCHES_KEY);
  } catch {
    return EMPTY;
  }
  if (raw === cachedRaw) return cachedList;
  cachedRaw = raw;
  cachedList = parse(raw);
  return cachedList;
}

function parse(raw: string | null): readonly string[] {
  if (!raw) return EMPTY;
  try {
    const value: unknown = JSON.parse(raw);
    if (!Array.isArray(value)) return EMPTY;
    return value.filter((v): v is string => typeof v === "string" && v.trim() !== "").slice(0, RECENT_SEARCHES_MAX);
  } catch {
    return EMPTY;
  }
}

function write(list: readonly string[]) {
  try {
    window.localStorage.setItem(RECENT_SEARCHES_KEY, JSON.stringify(list));
  } catch {
    // 저장할 수 없으면 조용히 넘어간다 (검색 자체는 계속 동작)
  }
  window.dispatchEvent(new Event(CHANGE_EVENT));
}

/** 맨 앞에 추가. 이미 있으면(앞뒤 공백·대소문자 무시) 앞으로 옮기고, 최대 개수를 넘으면 오래된 것부터 뺀다 */
export function addRecentSearch(query: string) {
  const q = query.trim();
  if (!q) return;
  const key = q.toLowerCase();
  write([q, ...readRecentSearches().filter((v) => v.toLowerCase() !== key)].slice(0, RECENT_SEARCHES_MAX));
}

export function removeRecentSearch(query: string) {
  write(readRecentSearches().filter((v) => v !== query));
}

export function clearRecentSearches() {
  write([]);
}

/** 바뀔 때 알림 (같은 탭은 CHANGE_EVENT, 다른 탭은 storage 이벤트) */
export function subscribeRecentSearches(listener: () => void): () => void {
  const onStorage = (e: StorageEvent) => {
    if (e.key === null || e.key === RECENT_SEARCHES_KEY) listener();
  };
  window.addEventListener(CHANGE_EVENT, listener);
  window.addEventListener("storage", onStorage);
  return () => {
    window.removeEventListener(CHANGE_EVENT, listener);
    window.removeEventListener("storage", onStorage);
  };
}

/** 서버에서 그릴 때는 저장소가 없으니 빈 목록 */
export function serverRecentSearches(): readonly string[] {
  return EMPTY;
}
