/** 관리자 API 응답·요청 타입 (백엔드 Res…DTO, Req…DTO). FR-ADM-01·05·09 */

export type Page<T> = { items: T[]; page: number; size: number; hasNext: boolean };

export type Option = { code: string; name: string };

export type ProductStatus = "ACTIVE" | "HIDDEN";

/** ResAdminProductSummaryDTO */
export type AdminProductSummary = {
  id: number;
  brand: string;
  name: string;
  categoryName: string;
  price: number | null;
  status: ProductStatus;
  imageUrl: string | null;
  ingredientCount: number;
  matchedCount: number;
  updatedAt: string;
};

/** ResAdminProductDTO */
export type AdminProduct = {
  id: number;
  brand: string;
  name: string;
  categoryCode: string;
  description: string | null;
  imageUrl: string | null;
  volume: string | null;
  price: number | null;
  ingredients: { rawName: string; ingredientId: number | null; standardName: string | null }[];
  skinTypes: string[];
  concernCodes: string[];
  sourceUrl: string | null;
  status: ProductStatus;
  updatedAt: string;
};

/** ReqAdminProductDTO */
export type AdminProductRequest = {
  brand: string;
  name: string;
  categoryCode: string;
  description: string;
  imageUrl: string;
  volume: string;
  price: number | null;
  ingredients: string;
  skinTypes: string[];
  concernCodes: string[];
  sourceUrl: string;
  status: ProductStatus;
};

/** ResAdminProductOptionsDTO */
export type AdminProductOptions = { categories: Option[]; skinTypes: Option[]; concerns: Option[] };

export type TrendTargetType = "PRODUCT" | "INGREDIENT";

/** ResTrendKeywordDTO */
export type TrendKeywordGroup = {
  id: number;
  anchor: boolean;
  targetType: TrendTargetType | null;
  targetId: number | null;
  targetName: string | null;
  groupName: string;
  keywords: string[];
  excludeKeywords: string[];
  active: boolean;
  updatedAt: string;
};

/** ReqTrendKeywordDTO */
export type TrendKeywordRequest = {
  targetType: TrendTargetType;
  targetId: number;
  groupName: string;
  keywords: string[];
  excludeKeywords: string[];
  active: boolean;
};

export type TrendTarget = { id: number; name: string };

export type CollectionStatus = "RUNNING" | "SUCCESS" | "PARTIAL" | "FAILED";

/** ResTrendCollectionBatchDTO */
export type TrendCollectionBatch = {
  id: number;
  periodStart: string;
  periodEnd: string;
  status: CollectionStatus;
  requestCount: number;
  errorMessage: string | null;
  startedAt: string;
  finishedAt: string | null;
};

export type ReviewAnalysisStatus = "PENDING" | "DONE" | "FAILED" | "EXCLUDED";

/** ResAdminReviewDTO */
export type AdminReview = {
  id: number;
  productId: number;
  brandName: string;
  productName: string;
  sourceName: string;
  content: string;
  rating: number | null;
  reviewerSkinType: string | null;
  writtenAt: string | null;
  analysisStatus: ReviewAnalysisStatus;
  hidden: boolean;
};

/** ResReviewAnalysisStatusDTO */
export type ReviewAnalysisState = {
  running: boolean;
  reviews: { pending: number; done: number; failed: number; excluded: number };
  lastRun: {
    startedAt: string;
    finishedAt: string;
    batches: number;
    done: number;
    failed: number;
    excluded: number;
    pending: number;
    stopReason: string | null;
    summariesCreated: number;
    summariesFailed: number;
  } | null;
};

/** ResReviewImportDTO */
export type ReviewImportResult = {
  saved: boolean;
  dryRun: boolean;
  totalRows: number;
  newReviews: number;
  duplicates: number;
  sourceId: number | null;
  errorCount: number;
  errors: { lineNo: number; column: string | null; message: string }[];
};
