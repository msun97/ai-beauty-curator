import { expect, type APIRequestContext } from "@playwright/test";

export type ProductSummary = { id: number; name: string; brandName: string };

/**
 * 테스트에 쓸 제품을 실제 목록 API에서 고른다.
 * 제품 ID를 코드에 박지 않아, 데이터를 다시 수집해도 테스트가 깨지지 않는다.
 */
export async function listProducts(request: APIRequestContext, size: number): Promise<ProductSummary[]> {
  const res = await request.get(`/api/products?size=${size}`);
  expect(res.ok(), "제품 목록 API가 응답해야 한다").toBeTruthy();
  const body = (await res.json()) as { items: ProductSummary[] };
  expect(body.items.length, `제품이 ${size}개 이상 있어야 한다`).toBeGreaterThanOrEqual(size);
  return body.items;
}
