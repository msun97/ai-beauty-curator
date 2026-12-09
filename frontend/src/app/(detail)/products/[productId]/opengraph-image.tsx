import { formatPrice } from "@/lib/format";
import { OG_CONTENT_TYPE, OG_SIZE, ogCardResponse } from "@/lib/og/card";
import { joinParts } from "@/lib/og/text";
import { parseId } from "@/lib/product/display";
import { getProduct } from "@/lib/product/getProduct";
import { SITE } from "@/lib/site";

/**
 * 상품 공유 미리보기 이미지 (FR-SHR-02). 상품 사진 대신 브랜드·상품명·카테고리·용량·가격을 담은 카드.
 * 상품 정보는 상세 화면과 같은 캐시(getProduct)를 쓴다. 없는 상품이면 사이트 기본 카드.
 */
export const alt = `${SITE.name} 상품 정보`;
export const size = OG_SIZE;
export const contentType = OG_CONTENT_TYPE;

export default async function Image({ params }: { params: Promise<{ productId: string }> }) {
  const id = parseId((await params).productId);
  const product = id === null ? null : await getProduct(id).catch(() => null);
  if (!product) {
    return ogCardResponse({ title: SITE.tagline });
  }
  return ogCardResponse({
    eyebrow: "상품",
    subtitle: product.brand.name,
    title: product.name,
    meta: joinParts([product.category.name, product.volume, formatPrice(product.price)]),
  });
}
