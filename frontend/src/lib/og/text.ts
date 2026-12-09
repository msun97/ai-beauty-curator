/**
 * 미리보기 카드에 넣을 문구를 길이에 맞게 자른다 (이미지 생성 도구는 줄 수 제한 CSS가 제한적이라 글자 수로 자름).
 * 이모지·한글 조합 문자를 깨뜨리지 않도록 코드 포인트 단위로 자르고, 잘렸으면 "…"를 붙인다.
 */
export function truncate(text: string, max: number): string {
  const chars = Array.from(text.trim().replace(/\s+/g, " "));
  return chars.length <= max
    ? chars.join("")
    : `${chars
        .slice(0, Math.max(1, max - 1))
        .join("")
        .trimEnd()}…`;
}

/** 메타 설명(og:description)용: 빈 값은 빼고 " · "로 잇는다 */
export function joinParts(parts: (string | null | undefined | false)[]): string {
  return parts.filter((p): p is string => typeof p === "string" && p.trim() !== "").join(" · ");
}
