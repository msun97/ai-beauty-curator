/** 비교 화면 표시 (FR-CMP-02) */

import type { CompatGate } from "@/lib/compat/badgeState";

import type { CompareColumn, CompareCompatStatus, CompareIngredient, CompareReviewTopic } from "./types";

/** 주제별 언급이 이보다 적으면 "참고용" (궁합 규칙의 리뷰 최소 표본과 같은 기준, V14 reviewMinSamples) */
export const TOPIC_MIN_SAMPLES = 10;

/** 성분의 화면 이름: 표준명, 매칭 전이면 표기 이름 그대로 */
export function ingredientName(i: CompareIngredient): string {
  return i.standardName ?? i.rawName;
}

export type IngredientSummary = {
  /** 비교하는 모든 제품에 든 성분 (표시 순서대로) */
  common: string[];
  /** 이 제품에만 있거나 일부 제품에만 든 성분. 매칭 전 성분은 같은지 알 수 없어 넣지 않는다 */
  different: string[];
  /** 든 내 기피 성분 */
  avoided: string[];
  /** 아직 표준 성분과 매칭되지 않아 공통·차이를 가리지 못한 성분 수 */
  unmatched: number;
};

/** 한 제품의 전성분을 공통·차이·기피로 나눈다. 같은 표준 성분이 여러 번 적혀 있으면 한 번만 */
export function summarizeIngredients(ingredients: readonly CompareIngredient[]): IngredientSummary {
  const summary: IngredientSummary = { common: [], different: [], avoided: [], unmatched: 0 };
  const seen = new Set<number>();
  for (const i of ingredients) {
    if (i.ingredientId === null) {
      summary.unmatched++;
      continue;
    }
    if (seen.has(i.ingredientId)) continue;
    seen.add(i.ingredientId);
    const name = ingredientName(i);
    (i.common ? summary.common : summary.different).push(name);
    if (i.avoided) summary.avoided.push(name);
  }
  return summary;
}

export type TopicTrend = {
  topic: string;
  label: string;
  /** 이 주제를 말한 리뷰 수 */
  total: number;
  /** 긍정 비율 0~100 (말한 리뷰가 없으면 null) */
  positiveRate: number | null;
  negativeRate: number | null;
  /** 표본이 적어 참고용 */
  lowSample: boolean;
};

/** 리뷰 주제별 경향을 막대 표시용으로 바꾼다 */
export function topicTrends(topics: readonly CompareReviewTopic[]): TopicTrend[] {
  return topics.map((t) => {
    const total = t.positive + t.neutral + t.negative;
    return {
      topic: t.topic,
      label: t.label,
      total,
      positiveRate: total === 0 ? null : Math.round((t.positive / total) * 100),
      negativeRate: total === 0 ? null : Math.round((t.negative / total) * 100),
      lowSample: total > 0 && total < TOPIC_MIN_SAMPLES,
    };
  });
}

/** 궁합 상태를 상품 상세와 같은 안내(CompatNotice)의 이유로 바꾼다. 볼 수 있으면 null */
export function compatGateOf(status: CompareCompatStatus): CompatGate | null {
  switch (status) {
    case "AVAILABLE":
      return null;
    case "LOGIN_REQUIRED":
      return "guest";
    case "PROFILE_REQUIRED":
      return "noProfile";
    case "CONSENT_REQUIRED":
      return "noConsent";
  }
}

/** 궁합을 볼 수 없을 때 궁합·기피 성분 칸에 쓰는 짧은 글 */
export function compatCellPlaceholder(status: CompareCompatStatus): string {
  switch (status) {
    case "LOGIN_REQUIRED":
      return "로그인하면 볼 수 있어요";
    case "PROFILE_REQUIRED":
      return "피부 프로필이 필요해요";
    case "CONSENT_REQUIRED":
      return "동의하면 볼 수 있어요";
    default:
      return "-";
  }
}

/** 공통·차이 성분 칸에 처음 보여줄 개수. 나머지는 전성분에서 본다 */
export const CHIP_LIMIT = 8;

/**
 * 칸에 보여줄 성분 이름. 강조할 이름(기피 성분)은 늘 보이고, 남은 자리를 표시 순서대로 채운다.
 * hidden은 접어 둔 개수.
 */
export function visibleChips(
  names: readonly string[],
  emphasis: readonly string[] = [],
  limit: number = CHIP_LIMIT,
): { shown: string[]; hidden: number } {
  const must = new Set(names.filter((n) => emphasis.includes(n)));
  let room = Math.max(0, limit - must.size);
  const shown = names.filter((n) => {
    if (must.has(n)) return true;
    if (room === 0) return false;
    room--;
    return true;
  });
  return { shown, hidden: names.length - shown.length };
}

/** 화면 위쪽 안내 한 줄 */
export function compareHeadline(count: number): string {
  return count === 1 ? "제품을 하나 더 담으면 나란히 비교할 수 있어요" : `제품 ${count}개의 정보를 한눈에 비교해요`;
}

/** 없거나 숨겨진 제품을 목록에서 뺐다는 안내 */
export function unavailableMessage(count: number): string {
  return `지금은 볼 수 없는 제품 ${count}개를 비교 목록에서 뺐어요.`;
}

/** 열 머리의 상품 이름 (화면 읽기 프로그램용 빼기 버튼 이름에도 쓴다) */
export function columnTitle(column: CompareColumn): string {
  return `${column.product.brandName} ${column.product.name}`;
}
