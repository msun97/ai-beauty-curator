/**
 * 비교 목록·비교 화면이 쓰는 백엔드 응답 타입 (FR-CMP-01·02). 백엔드 DTO와 같은 모양으로 둔다.
 */

import type { CompatResult } from "@/lib/compat/types";
import type { ProductCard } from "@/lib/search/types";

/** 담을 수 있는 최대 개수 (백엔드 CompareListService.MAX_ITEMS와 같다) */
export const COMPARE_MAX_ITEMS = 3;

/** ResCompareListDTO.Item */
export type CompareListItem = { product: ProductCard; addedAt: string };

/** ResCompareListDTO. items는 담은 순서대로 (비교 화면의 열 순서) */
export type CompareList = {
  items: CompareListItem[];
  /** 카테고리가 다른 상품이 섞여 있으면 true */
  mixedCategory: boolean;
  maxItems: number;
};

/**
 * 비교 목록을 어디에 둘지.
 * - member: 회원. 계정 목록을 쓴다
 * - guest: 비회원·로그인 만료. 브라우저 목록을 쓴다
 * - unavailable: 회원 목록을 불러오지 못함. 브라우저에 잘못 담지 않게 담기를 막는다
 */
export type CompareOwner = { kind: "member"; list: CompareList } | { kind: "guest" } | { kind: "unavailable" };

/** ResCompareMergeDTO. notAdded는 없거나 숨긴 상품, 자리가 없어 못 담은 상품 */
export type CompareMergeResult = { list: CompareList; notAdded: number[] };

/** ResCompareDTO.Ingredient */
export type CompareIngredient = {
  /** 표시 순서 (1부터) */
  order: number;
  /** 제품에 표기된 이름 그대로 */
  rawName: string;
  /** 매칭된 표준 성분. 매칭 전이면 null */
  ingredientId: number | null;
  standardName: string | null;
  /** 비교하는 모든 상품에 든 성분이면 true (매칭 전 성분은 늘 false) */
  common: boolean;
  /** 내 기피 성분이면 true. 궁합을 볼 수 없으면 늘 false */
  avoided: boolean;
};

/** ResCompareDTO.ReviewTopic. 주제·감성별 리뷰 수 (한 리뷰가 여러 번 말해도 1건). 주제 6개가 늘 같은 순서로 온다 */
export type CompareReviewTopic = {
  /** MOISTURE·TEXTURE·SCENT·FEEL·PRICE·LASTING */
  topic: string;
  /** 화면 이름 (보습, 발림성 등) */
  label: string;
  positive: number;
  neutral: number;
  negative: number;
};

/** ResCompareDTO.Product. 열 하나 */
export type CompareColumn = {
  product: ProductCard;
  /** 전성분 (표시 순서대로) */
  ingredients: CompareIngredient[];
  /** 아직 집계 전이면 빈 목록 */
  reviewTopics: CompareReviewTopic[];
  /** compatStatus가 AVAILABLE이 아니면 null */
  compat: CompatResult | null;
};

/** 궁합을 보여줄 수 있는지와 아니면 그 이유 */
export type CompareCompatStatus = "AVAILABLE" | "LOGIN_REQUIRED" | "CONSENT_REQUIRED" | "PROFILE_REQUIRED";

/** ResCompareDTO */
export type Comparison = {
  /** 보낸 순서대로 (열 순서) */
  products: CompareColumn[];
  mixedCategory: boolean;
  /** 없거나 숨긴 상품. 화면은 비교 목록에서 지운다 */
  unavailableProductIds: number[];
  compatStatus: CompareCompatStatus;
};
