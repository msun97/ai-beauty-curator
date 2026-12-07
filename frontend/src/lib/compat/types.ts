/** 궁합 배지 (백엔드 ResCompatDTO.Badge, FR-REC-01) */
export type CompatBadgeCode = "GOOD" | "CHECK" | "AVOID" | "NO_DATA";

/** ResCompatBadgesDTO.Item. 목록 카드의 배지와 핵심 이유 한 줄 */
export type CompatBadge = {
  productId: number;
  badge: { code: CompatBadgeCode; label: string };
  reason: string;
};

/** ResCompatBadgesDTO */
export type CompatBadges = { items: CompatBadge[] };

/** 궁합 근거 항목 (백엔드 Factor). 화면에는 받은 순서(피부 고민·피부 타입·선호 성분·가격·리뷰 경향)대로 보여준다 */
export type CompatFactorCode = "CONCERN" | "SKIN_TYPE" | "PREFERRED" | "PRICE" | "REVIEW";

/**
 * ResCompatDTO.Factor. 항목 하나의 근거 (FR-REC-02).
 * available이 false면 정보가 없어 계산에 넣지 않은 항목이고, message에 그 이유가 있다 (score·weight는 0).
 */
export type CompatFactor = {
  factor: CompatFactorCode;
  available: boolean;
  /** 0~100 */
  score: number;
  /** 실제로 쓴 가중치 (리뷰 표본이 적으면 줄어든 값) */
  weight: number;
  message: string;
};

/** ResCompatDTO.AvoidedIngredient. 들어 있는 기피 성분과 상품 전성분에 적힌 이름 */
export type CompatAvoidedIngredient = {
  ingredientId: number;
  standardName: string;
  rawName: string;
};

/** ResCompatDTO. 상품 하나의 궁합 (상품 상세의 궁합 박스·궁합 상세, FR-REC-01·02·09) */
export type CompatResult = {
  productId: number;
  badge: { code: CompatBadgeCode; label: string };
  /** 0~100. 기피 성분 포함·데이터 부족이면 점수로 판정하지 않아 null */
  score: number | null;
  /** 핵심 이유 한 줄 */
  reason: string;
  factors: CompatFactor[];
  avoided: CompatAvoidedIngredient[];
  /** 함께 보여줄 안내 (예: 민감한 편인데 기피 성분이 없을 때) */
  notices: string[];
  /** 고지 문구 (FR-REC-09) */
  disclaimer: string;
};
