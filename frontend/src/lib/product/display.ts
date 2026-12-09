import type { IngredientPreferences, PreferenceType } from "@/lib/search/types";

import type { DataIssue, ProductDetail, ProductIngredient, SkinTypeCode } from "./types";

/** 피부 타입 이름 (백엔드 SkinType.label과 같게) */
export const SKIN_TYPE_LABEL: Record<SkinTypeCode, string> = {
  DRY: "건성",
  OILY: "지성",
  COMBINATION: "복합성",
  NORMAL: "중성",
};

/**
 * 데이터 부족 사유를 사용자 문구로 바꾼다 (FR-PRD-03).
 * 확인되지 않은 성분은 몇 개인지 함께 알려준다.
 */
export function dataIssueMessages(product: Pick<ProductDetail, "dataStatus" | "ingredients">): string[] {
  return product.dataStatus.issues.map((issue: DataIssue) => {
    switch (issue) {
      case "INGREDIENTS_INCOMPLETE":
        return "전성분 정보가 없거나 일부만 있어요.";
      case "UNMATCHED_INGREDIENTS": {
        const unmatched = product.ingredients.filter((i) => i.ingredientId === null).length;
        return unmatched > 0 ? `아직 확인되지 않은 성분이 ${unmatched}개 있어요.` : "아직 확인되지 않은 성분이 있어요.";
      }
      default:
        return "궁합을 판단할 정보가 부족해요.";
    }
  });
}

const DATE = new Intl.DateTimeFormat("ko-KR", {
  timeZone: "Asia/Seoul",
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
});

/** "2026-11-20" 또는 ISO 시각 → "2026. 11. 20." (한국 시간). 없거나 잘못됐으면 null */
export function formatDate(value: string | null | undefined): string | null {
  if (!value) return null;
  // 날짜만 있는 값(LocalDate)은 UTC 자정으로 해석되면 하루 밀릴 수 있어 한국 시간 정오로 읽는다
  const date = new Date(/^\d{4}-\d{2}-\d{2}$/.test(value) ? `${value}T12:00:00+09:00` : value);
  return Number.isNaN(date.getTime()) ? null : DATE.format(date);
}

/** 주소의 상품·성분 ID. 1 이상의 정수가 아니면 null (화면은 404) */
export function parseId(raw: string): number | null {
  return /^[1-9]\d{0,15}$/.test(raw) ? Number(raw) : null;
}

export type MarkedIngredient = ProductIngredient & { preference: PreferenceType | null };

/**
 * 전성분에 내 선호·기피 표시를 붙이고 개수를 센다 (기획서 5.3: 기피 성분은 숨기지 않고 알려준다).
 * 같은 표준 성분이 두 줄에 나와도(표기만 다름) 성분 기준으로 한 번만 센다. 비회원이면 표시 없음.
 */
export function markIngredients(
  ingredients: ProductIngredient[],
  preferences: IngredientPreferences | null,
): { items: MarkedIngredient[]; preferredCount: number; avoidedCount: number } {
  const preferred = new Set(preferences?.preferred.items.map((i) => i.ingredientId));
  const avoided = new Set(preferences?.avoided.items.map((i) => i.ingredientId));
  const items = ingredients.map((ingredient) => {
    const id = ingredient.ingredientId;
    const preference: PreferenceType | null =
      id === null ? null : avoided.has(id) ? "AVOIDED" : preferred.has(id) ? "PREFERRED" : null;
    return { ...ingredient, preference };
  });
  const distinct = (type: PreferenceType) =>
    new Set(items.filter((i) => i.preference === type).map((i) => i.ingredientId)).size;
  return { items, preferredCount: distinct("PREFERRED"), avoidedCount: distinct("AVOIDED") };
}

/** http(s) 주소만 링크로 연다 (출처 데이터에 다른 형식이 섞여도 안전하게). 아니면 null */
export function safeExternalUrl(url: string | null | undefined): string | null {
  if (!url) return null;
  try {
    const parsed = new URL(url);
    return parsed.protocol === "https:" || parsed.protocol === "http:" ? parsed.toString() : null;
  } catch {
    return null;
  }
}
