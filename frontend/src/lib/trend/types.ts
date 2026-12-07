/**
 * 홈 트렌드 피드가 쓰는 백엔드 응답 타입 (FR-TRD-01·02·04, docs/trend.md 3장). 백엔드 DTO와 같은 모양으로 둔다.
 */

import type { ProductCard } from "@/lib/search/types";

export type TrendTab = "products" | "ingredients";

export type RankChange = "UP" | "DOWN" | "SAME" | "NEW";

/** ResTrendBasisDTO. 순위의 기준이 된 주간 스냅샷 */
export type TrendBasis = {
  /** 다음 페이지를 같은 스냅샷에서 받으려면 이 값을 넘긴다 */
  snapshotId: number;
  /** 대상 주 월요일 (yyyy-MM-dd) */
  periodStart: string;
  /** 대상 주 일요일 */
  periodEnd: string;
  methodVersion: string;
  /** 지난주 스냅샷이 아직 없어 직전 스냅샷을 보여주는 중 (NFR-REL-03) */
  delayed: boolean;
};

/** ResTrendPageDTO */
export type TrendPage<T> = {
  /** 스냅샷이 아직 하나도 없으면 null (items도 비어 있다) */
  basis: TrendBasis | null;
  items: T[];
  page: number;
  size: number;
  hasNext: boolean;
};

/** ResTrendRankDTO. 증가율은 % 단위이고, 신호가 없으면 null */
export type TrendRank = {
  rank: number;
  rankChange: RankChange;
  /** 지난주 순위. NEW면 null */
  previousRank: number | null;
  searchGrowthRate: number | null;
  serviceGrowthRate: number | null;
};

/** ResTrendProductDTO */
export type TrendProduct = { rank: TrendRank; product: ProductCard };

/** ResTrendIngredientDTO */
export type TrendIngredient = {
  rank: TrendRank;
  ingredient: {
    id: number;
    standardName: string;
    /** 일반적 특성. 화면은 한 줄로 줄여 보여준다 */
    description: string | null;
    productCount: number;
  };
};

/** ResTrendCriteriaDTO. 순위 산정 기준 바텀시트 */
export type TrendCriteria = {
  methodVersion: string;
  searchWeight: number;
  serviceWeight: number;
  /** 대상 주와 비교하는 직전 주 수 */
  baseWeeks: number;
  /** 이 증가율(%) 이상은 만점 */
  growthCap: number;
  minSearchBase: number;
  minServiceBase: number;
  maxItems: number;
};
