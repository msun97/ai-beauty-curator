/** 상품 상세 응답 (백엔드 ResProductDetailDTO, FR-PRD-02) */

export type SkinTypeCode = "DRY" | "OILY" | "COMBINATION" | "NORMAL";

/** 궁합을 판정할 수 없는 이유 (FR-PRD-03, 백엔드 DataIssue) */
export type DataIssue = "INGREDIENTS_INCOMPLETE" | "UNMATCHED_INGREDIENTS";

export type ProductIngredient = {
  /** 표시 순서 (1부터) */
  order: number;
  /** 제품에 표기된 이름 그대로 */
  rawName: string;
  /** 매칭된 표준 성분. 매칭 전이면 null */
  ingredientId: number | null;
  standardName: string | null;
};

export type ProductDetail = {
  id: number;
  name: string;
  brand: { id: number; name: string };
  category: { code: string; name: string };
  description: string | null;
  imageUrl: string | null;
  volume: string | null;
  price: number | null;
  priceUpdatedAt: string | null;
  skinTypes: SkinTypeCode[];
  concerns: { code: string; name: string }[];
  ingredients: ProductIngredient[];
  dataStatus: { sufficient: boolean; issues: DataIssue[] };
  source: { name: string; url: string | null; collectedAt: string | null };
};
