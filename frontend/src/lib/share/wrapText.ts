/**
 * 정해진 너비 안에서 줄을 나눈다 (캔버스에는 자동 줄바꿈이 없다).
 * 띄어쓰기에서 먼저 나누고(한국어 낱말이 중간에 잘리지 않게), 한 낱말이 한 줄보다 길면 글자 단위로 나눈다.
 * maxLines를 넘으면 마지막 줄 끝을 "…"로 줄인다.
 *
 * @param measure 글자 폭을 재는 함수 (캔버스의 measureText). 테스트에서는 글자 수로 바꿔 넣는다
 */
export function wrapText(text: string, maxWidth: number, measure: (s: string) => number, maxLines: number): string[] {
  const lines: string[] = [];
  let current = "";

  const pushChars = (word: string) => {
    for (const ch of Array.from(word)) {
      if (current && measure(current + ch) > maxWidth) {
        lines.push(current);
        current = ch;
      } else {
        current += ch;
      }
    }
  };

  for (const word of text.trim().split(/\s+/).filter(Boolean)) {
    const candidate = current ? `${current} ${word}` : word;
    if (measure(candidate) <= maxWidth) {
      current = candidate;
    } else if (measure(word) <= maxWidth) {
      if (current) lines.push(current);
      current = word;
    } else {
      if (current) current += " ";
      pushChars(word);
    }
  }
  if (current) lines.push(current);

  if (lines.length <= maxLines) return lines;
  const kept = lines.slice(0, maxLines);
  let last = kept[maxLines - 1];
  while (last && measure(`${last}…`) > maxWidth) {
    last = Array.from(last).slice(0, -1).join("");
  }
  kept[maxLines - 1] = `${last.trimEnd()}…`;
  return kept;
}
