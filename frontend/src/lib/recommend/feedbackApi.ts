import "client-only";

import { clientApi } from "@/lib/api/client";
import type { Page } from "@/lib/search/types";

import type { FeedbackProduct, FeedbackType, RecommendationFeedback } from "./types";

const PATH = "/api/users/me/recommendation-feedbacks";

/**
 * 추천 상품에 "관심 있어요 / 관심 없어요"를 남긴다 (FR-REC-06). 상품마다 하나만 남고 다시 누르면 바뀐다.
 * recommendationId는 피드백을 누른 추천 결과의 ID (그 추천의 항목에 연결된다).
 * "관심 없어요"는 다음 추천부터 빠진다 (지금 보이는 추천은 그대로).
 */
export async function giveFeedback(
  productId: number,
  feedback: FeedbackType,
  recommendationId: number | null,
): Promise<RecommendationFeedback> {
  return clientApi.put<RecommendationFeedback>(`${PATH}/${productId}`, {
    feedback,
    ...(recommendationId === null ? {} : { recommendationId }),
  });
}

/** 피드백 취소 ("관심 없어요" 되돌리기). 없어도 성공한다 */
export async function cancelFeedback(productId: number): Promise<void> {
  await clientApi.delete<void>(`${PATH}/${productId}`);
}

/** 내 피드백 목록 (최근 것부터, 상품 카드 포함). 숨긴 상품은 빠진다 */
export async function fetchFeedbacks(feedback: FeedbackType | null, page: number): Promise<Page<FeedbackProduct>> {
  const query = new URLSearchParams({ page: String(page) });
  if (feedback) query.set("feedback", feedback);
  return clientApi.get<Page<FeedbackProduct>>(`${PATH}?${query}`);
}
