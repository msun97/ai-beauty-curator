import type { DataIssue, ProductDetail, SkinTypeCode } from "./types";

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
