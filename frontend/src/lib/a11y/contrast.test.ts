import { readFileSync } from "node:fs";
import { join } from "node:path";

import { describe, expect, it } from "vitest";

import { contrastRatio, readColorTokens } from "./contrast";

const tokens = readColorTokens(readFileSync(join(__dirname, "../../app/globals.css"), "utf8"));

/**
 * 화면에서 실제로 글자색·배경색으로 함께 쓰는 조합 (NFR-UX-03: 본문 글자 대비 4.5:1 이상).
 * 새 조합을 쓰면 여기에 더한다. muted 글자는 brand-light 배경 위에 쓰지 않는다 (4.47).
 */
const TEXT_PAIRS: [text: string, background: string][] = [
  ["ink", "surface"],
  ["ink", "surface-muted"],
  ["ink", "brand-tint"],
  ["ink", "badge-check-bg"],
  ["muted", "surface"],
  ["muted", "surface-muted"],
  ["muted", "brand-tint"],
  ["brand", "surface"],
  ["brand", "surface-muted"],
  ["brand", "brand-light"],
  ["brand", "brand-tint"],
  ["brand-dark", "brand-light"],
  ["surface", "brand"],
  ["surface", "ink-strong"],
  ["badge-good", "badge-good-bg"],
  ["badge-check", "badge-check-bg"],
  ["badge-avoid", "badge-avoid-bg"],
  ["badge-lack", "badge-lack-bg"],
  ["danger", "danger-bg"],
  ["danger", "surface"],
  ["success", "success-bg"],
];

describe("색 대비 (NFR-UX-03)", () => {
  it("대비 계산이 WCAG 기준값과 같다", () => {
    expect(contrastRatio("#000000", "#ffffff")).toBeCloseTo(21, 5);
    expect(contrastRatio("#777777", "#ffffff")).toBeCloseTo(4.48, 2);
  });

  it.each(TEXT_PAIRS)("%s 글자 / %s 배경은 4.5:1 이상", (text, background) => {
    expect(tokens[text], `--color-${text}`).toBeDefined();
    expect(tokens[background], `--color-${background}`).toBeDefined();
    expect(contrastRatio(tokens[text], tokens[background])).toBeGreaterThanOrEqual(4.5);
  });

  it("subtle·disabled는 글자에 쓰면 안 되는 색으로 남아 있다 (아이콘·장식 전용)", () => {
    expect(contrastRatio(tokens.subtle, tokens.surface)).toBeLessThan(4.5);
    expect(contrastRatio(tokens.disabled, tokens.surface)).toBeLessThan(4.5);
  });
});
