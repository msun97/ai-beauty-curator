/** 다른 이름을 처음에 몇 개까지 보여줄지 (나머지는 "더보기") */
export const ALIAS_PREVIEW_COUNT = 5;

/**
 * 다른 이름 목록을 처음 보여줄 것과 접어 둘 것으로 나눈다.
 * 표준명·영문명과 같은 이름(대소문자·띄어쓰기 무시)과 중복은 뺀다 (화면에 같은 말이 반복되지 않게).
 */
export function splitAliases(
  aliases: string[],
  exclude: (string | null)[],
  limit = ALIAS_PREVIEW_COUNT,
): { shown: string[]; hidden: string[] } {
  const key = (v: string) => v.replace(/\s+/g, "").toLowerCase();
  const seen = new Set(exclude.filter((v): v is string => !!v).map(key));
  const unique: string[] = [];
  for (const alias of aliases) {
    const k = key(alias);
    if (!k || seen.has(k)) continue;
    seen.add(k);
    unique.push(alias.trim());
  }
  return { shown: unique.slice(0, limit), hidden: unique.slice(limit) };
}
