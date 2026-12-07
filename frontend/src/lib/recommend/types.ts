import type { CompatFactor } from "@/lib/compat/types";
import type { ProductCard } from "@/lib/search/types";

/** 추천에서 뺀 이유 (백엔드 ExclusionReason, docs/scoring.md 5장). 선언 순서가 판정 순서다 */
export type ExclusionReason = "AVOIDED_INGREDIENT" | "NOT_INTERESTED" | "INSUFFICIENT_DATA";

/** ResRecommendationDTO.Exclusion (FR-REC-04) */
export type RecommendationExclusion = {
  /** 추천에서 뺀 상품 수 */
  total: number;
  /** 이유별 개수. 0개인 이유는 없을 수 있다 */
  counts: Partial<Record<ExclusionReason, number>>;
  /** 화면 안내 문구 (0개인 이유는 없음). 예: "기피 성분이 포함된 제품 8개를 제외했어요" */
  messages: string[];
};

/** ResRecommendationDTO.Item. 추천 상품 하나 (FR-REC-02·03) */
export type RecommendationItem = {
  /** 1부터. 그 뒤 숨겨진 상품은 빠져 번호가 건너뛸 수 있다 */
  rank: number;
  product: ProductCard;
  /** 추천에는 기피 성분·데이터 부족 상품이 빠져 GOOD(잘 맞아요)·CHECK(확인 필요)만 온다 */
  badge: { code: "GOOD" | "CHECK"; label: string };
  /** 0~100 */
  score: number;
  /** 카드에 보여줄 핵심 이유 한 줄 */
  reason: string;
  /** 항목별 근거 (피부 고민·피부 타입·선호 성분·가격·리뷰 경향 순서) */
  factors: CompatFactor[];
  notices: string[];
  /** 지금 이 상품에 남아 있는 피드백 (추천을 만든 뒤 남긴 것도 보인다). 없으면 null */
  feedback: FeedbackType | null;
};

/** ResRecommendationDTO. 개인화 추천 결과 (FR-REC-02·03·04·07·09) */
export type Recommendation = {
  /** 피드백을 남길 때 함께 보낸다 (추천 항목 연결) */
  id: number;
  ruleVersion: string;
  /** 계산 시각 (ISO) */
  createdAt: string;
  /** 카테고리별 추천이면 그 카테고리, 전체면 null */
  category: { code: string; name: string } | null;
  /** 이 결과를 만든 뒤 피부 프로필(선호·기피 성분 포함)이 바뀌었는지 → 다시 추천받기를 권한다 */
  profileChanged: boolean;
  /** 이 결과를 만든 뒤 추천 기준(규칙 버전)이 바뀌었는지 → "추천 기준이 바뀌었어요" */
  ruleChanged: boolean;
  exclusion: RecommendationExclusion;
  /** 고지 문구 (FR-REC-09) */
  disclaimer: string;
  items: RecommendationItem[];
};

/** 추천 피드백 (백엔드 FeedbackType, FR-REC-06) */
export type FeedbackType = "INTERESTED" | "NOT_INTERESTED";

/** ResRecommendationFeedbackDTO. 남아 있는 피드백 */
export type RecommendationFeedback = {
  productId: number;
  feedback: FeedbackType;
  /** 연결된 추천 항목. 연결하지 않았거나 그 추천이 지워졌으면 null */
  recommendationItemId: number | null;
  createdAt: string;
};

/** ResRecommendationFeedbackProductDTO. 피드백 목록의 한 줄 ("관심 없어요" 되돌리기) */
export type FeedbackProduct = {
  product: ProductCard;
  feedback: FeedbackType;
  createdAt: string;
};
