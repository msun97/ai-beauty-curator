import { apiFetch, clientApi } from "@/lib/api/client";
import { readBody, toApiError } from "@/lib/api/errors";

import type {
  AdminProduct,
  AdminProductOptions,
  AdminProductRequest,
  AdminProductSummary,
  AdminReview,
  Page,
  ReviewAnalysisState,
  ReviewImportResult,
  TrendCollectionBatch,
  TrendKeywordGroup,
  TrendKeywordRequest,
  TrendTarget,
  TrendTargetType,
} from "./types";

function query(params: Record<string, string | number | boolean | null | undefined>): string {
  const search = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== null && value !== undefined && value !== "") search.set(key, String(value));
  });
  const text = search.toString();
  return text ? `?${text}` : "";
}

/** 관리자 API (/api/admin/**, 관리자만). 화면은 모두 클라이언트에서 불러온다 */
export const adminApi = {
  products: (params: { query?: string; page?: number }) =>
    clientApi.get<Page<AdminProductSummary>>(`/api/admin/products${query({ ...params, size: 20 })}`),
  product: (id: number) => clientApi.get<AdminProduct>(`/api/admin/products/${id}`),
  productOptions: () => clientApi.get<AdminProductOptions>("/api/admin/products/options"),
  createProduct: (body: AdminProductRequest) => clientApi.post<AdminProduct>("/api/admin/products", body),
  updateProduct: (id: number, body: AdminProductRequest) => clientApi.put<AdminProduct>(`/api/admin/products/${id}`, body),

  trendKeywords: () => clientApi.get<TrendKeywordGroup[]>("/api/admin/trend-keywords"),
  createTrendKeyword: (body: TrendKeywordRequest) => clientApi.post<TrendKeywordGroup>("/api/admin/trend-keywords", body),
  updateTrendKeyword: (id: number, body: TrendKeywordRequest) =>
    clientApi.put<TrendKeywordGroup>(`/api/admin/trend-keywords/${id}`, body),
  trendTargets: (type: TrendTargetType, q: string) =>
    clientApi.get<TrendTarget[]>(`/api/admin/trend-keywords/targets${query({ type, query: q })}`),
  trendCollections: () => clientApi.get<TrendCollectionBatch[]>("/api/admin/trend-collections?limit=10"),

  reviews: (params: { query?: string; hidden?: boolean | null; productId?: number | null; page?: number }) =>
    clientApi.get<Page<AdminReview>>(`/api/admin/reviews${query({ ...params, size: 20 })}`),
  setReviewHidden: (id: number, hidden: boolean) =>
    clientApi.patch<void>(`/api/admin/reviews/${id}/visibility`, { hidden }),
  analysisStatus: () => clientApi.get<ReviewAnalysisState>("/api/admin/reviews/analysis/status"),
  runAnalysis: () => clientApi.post<void>("/api/admin/reviews/analysis/run"),
  retryFailedAnalysis: () =>
    clientApi.post<{ requeued: number; summariesRequeued: number }>("/api/admin/reviews/analysis/retry-failed"),

  /** 리뷰 파일(TSV) 일괄 등록. multipart라 JSON 헬퍼 대신 apiFetch로 보낸다 (Content-Type은 브라우저가 정한다) */
  importReviews: async (form: FormData): Promise<ReviewImportResult> => {
    const res = await apiFetch("/api/admin/reviews/import", { method: "POST", body: form, timeoutMs: 60_000 });
    if (!res.ok) throw await toApiError(res);
    return readBody<ReviewImportResult>(res);
  },
};
