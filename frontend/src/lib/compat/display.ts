import type { IconName } from "@/components/ui/Icon";

import type { CompatAvoidedIngredient, CompatBadgeCode, CompatFactor, CompatFactorCode } from "./types";

/**
 * 궁합 화면 문구 (FR-REC-01·02). 점수와 근거를 사용자가 읽기 쉬운 말로 바꾼다.
 * 효능·안전성을 판정하는 표현("안전해요", "효과가 있어요")은 쓰지 않는다 (FR-REC-09).
 */

/** 근거 항목의 이름과 아이콘 */
export const FACTOR_META: Record<CompatFactorCode, { label: string; icon: IconName }> = {
  CONCERN: { label: "피부 고민", icon: "heart" },
  SKIN_TYPE: { label: "피부 타입", icon: "user" },
  PREFERRED: { label: "선호 성분", icon: "flask" },
  PRICE: { label: "가격", icon: "tag" },
  REVIEW: { label: "리뷰 경향", icon: "sparkle" },
};

const HEADLINE: Record<CompatBadgeCode, string> = {
  GOOD: "피부와 잘 맞을 것 같아요",
  CHECK: "확인해 볼 점이 있어요",
  AVOID: "기피 성분이 들어 있어요",
  NO_DATA: "궁합을 판단하기 어려워요",
};

/** 궁합 박스·상세의 큰 제목. 닉네임이 있으면 "하린님 피부와 잘 맞을 것 같아요"처럼 붙인다 */
export function compatHeadline(code: CompatBadgeCode, nickname?: string | null): string {
  const text = HEADLINE[code] ?? HEADLINE.NO_DATA;
  if (code === "GOOD") return nickname ? `${nickname}님 ${text}` : `내 ${text}`;
  return text;
}

/**
 * 적합도 점수 표시. 기피 성분 포함·데이터 부족처럼 점수로 판정하지 않으면 null.
 * 확인 필요(정보가 적은 경우)는 참고 점수임을 밝힌다.
 */
export function scoreText(code: CompatBadgeCode, score: number | null): string | null {
  if (score === null || code === "AVOID" || code === "NO_DATA") return null;
  const rounded = Math.round(score);
  return code === "CHECK" ? `참고 적합도 ${rounded}점` : `적합도 ${rounded}점`;
}

/**
 * 계산에 넣은 항목마다 실제 비중(%). 정보가 없어 뺀 항목은 나머지 가중치로 다시 나누므로 (docs/scoring.md 2장)
 * 화면에도 그 비율을 보여준다. 반올림 때문에 합이 100에서 1쯤 벗어날 수 있다.
 */
export function factorShares(factors: CompatFactor[]): Partial<Record<CompatFactorCode, number>> {
  const used = factors.filter((f) => f.available && f.weight > 0);
  const sum = used.reduce((acc, f) => acc + f.weight, 0);
  const shares: Partial<Record<CompatFactorCode, number>> = {};
  if (sum === 0) return shares;
  for (const f of used) shares[f.factor] = Math.round((f.weight / sum) * 100);
  return shares;
}

/** 항목 점수의 정도. 70점 이상(잘 맞아요 기준)은 good, 30점 미만은 low */
export function factorLevel(factor: CompatFactor): "good" | "mid" | "low" | "off" {
  if (!factor.available) return "off";
  if (factor.score >= 70) return "good";
  if (factor.score < 30) return "low";
  return "mid";
}

function normalize(name: string): string {
  return name.replace(/\s+/g, "").toLowerCase();
}

/**
 * 기피 성분이 상품에 어떤 이름으로 들어 있는지 (FR-REC-02).
 * 표기 이름이 표준 이름과 같으면(띄어쓰기·대소문자만 다르면) 따로 보여주지 않는다.
 */
export function avoidedRawName(item: CompatAvoidedIngredient): string | null {
  const raw = item.rawName.trim();
  if (!raw || normalize(raw) === normalize(item.standardName)) return null;
  return raw;
}
