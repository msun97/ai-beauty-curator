import type { FeedbackType, Recommendation, RecommendationExclusion } from "./types";

/**
 * 추천 화면 문구 (FR-REC-03·04, docs/scoring.md 5·7장).
 * 효능·안전성을 판정하는 표현은 쓰지 않는다 (FR-REC-09).
 */

const CODE = /^[A-Z_]{1,30}$/;

/** 주소의 카테고리. 알려진 카테고리가 아니면 null(전체)로 본다 (백엔드 400을 피함) */
export function parseRecommendCategory(
  raw: string | string[] | undefined,
  categories: { code: string }[],
): string | null {
  const value = Array.isArray(raw) ? raw[0] : raw;
  if (!value || !CODE.test(value)) return null;
  return categories.some((c) => c.code === value) ? value : null;
}

/** 제외 안내 문구 (FR-REC-04). 뺀 상품이 없으면 빈 배열 → 안내를 숨긴다 */
export function exclusionMessages(exclusion: RecommendationExclusion): string[] {
  if (exclusion.total <= 0) return [];
  return exclusion.messages.filter((m) => m.trim() !== "");
}

/** "관심 없어요"로 뺀 상품이 있는지 → 제외 안내에 되돌리기(관리) 링크를 단다 */
export function hasNotInterested(exclusion: RecommendationExclusion): boolean {
  return (exclusion.counts.NOT_INTERESTED ?? 0) > 0;
}

/**
 * 저장된 추천이 지금과 달라졌을 때의 안내. 바뀐 게 없으면 null.
 * 프로필(선호·기피 성분 포함)이나 추천 기준(규칙 버전)이 바뀌면 다시 추천받기를 권한다 (FR-PRF-04, FR-ADM-08).
 */
export function staleNotice(
  recommendation: Pick<Recommendation, "profileChanged" | "ruleChanged">,
): { title: string; description: string } | null {
  const { profileChanged, ruleChanged } = recommendation;
  if (profileChanged && ruleChanged) {
    return {
      title: "피부 프로필과 추천 기준이 바뀌었어요",
      description: "지금 프로필과 기준으로 다시 추천받아 보세요.",
    };
  }
  if (ruleChanged) {
    return { title: "추천 기준이 바뀌었어요", description: "바뀐 기준으로 다시 추천받아 보세요." };
  }
  if (profileChanged) {
    return { title: "피부 프로필이 바뀌었어요", description: "바뀐 프로필로 다시 추천받아 보세요." };
  }
  return null;
}

const COMPUTED_AT = new Intl.DateTimeFormat("ko-KR", {
  timeZone: "Asia/Seoul",
  month: "long",
  day: "numeric",
  hour: "numeric",
  minute: "2-digit",
});

/** "12월 7일 오후 3:05에 추천받았어요" (한국 시간). 시각이 잘못됐으면 null */
export function computedAtText(iso: string): string | null {
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? null : `${COMPUTED_AT.format(date)}에 추천받았어요`;
}

/** 피드백 버튼을 눌렀을 때 남을 피드백. 이미 눌린 버튼을 다시 누르면 취소(null)한다 */
export function nextFeedback(current: FeedbackType | null, clicked: FeedbackType): FeedbackType | null {
  return current === clicked ? null : clicked;
}

/** 추천 상품이 하나도 없을 때의 안내. 다 빠진 경우와 후보 자체가 없는 경우를 나눈다 */
export function emptyText(exclusion: RecommendationExclusion): { title: string; description: string } {
  if (exclusion.total > 0) {
    return {
      title: "추천할 수 있는 제품이 없어요",
      description: "아래 이유로 모든 제품을 제외했어요. 기피 성분이나 관심 없어요 표시를 확인해 보세요.",
    };
  }
  return { title: "아직 추천할 제품이 없어요", description: "제품이 더 모이면 추천해 드릴게요." };
}
