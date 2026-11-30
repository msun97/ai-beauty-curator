import { formatCount } from "@/lib/format";
import { getIngredient } from "@/lib/ingredient/getIngredient";
import { OG_CONTENT_TYPE, OG_SIZE, ogCardResponse } from "@/lib/og/card";
import { parseId } from "@/lib/product/display";
import { SITE } from "@/lib/site";

/**
 * 성분 공유 미리보기 이미지 (FR-SHR-02). 성분명·영문명·포함 제품 수를 담은 카드.
 * 성분 정보는 상세 화면과 같은 캐시(getIngredient)를 쓴다. 없는 성분이면 사이트 기본 카드.
 */
export const alt = `${SITE.name} 성분 정보`;
export const size = OG_SIZE;
export const contentType = OG_CONTENT_TYPE;

export default async function Image({ params }: { params: Promise<{ ingredientId: string }> }) {
  const id = parseId((await params).ingredientId);
  const ingredient = id === null ? null : await getIngredient(id).catch(() => null);
  if (!ingredient) {
    return ogCardResponse({ title: SITE.tagline });
  }
  return ogCardResponse({
    eyebrow: "성분",
    subtitle: ingredient.inciName,
    title: ingredient.standardName,
    meta:
      ingredient.productCount > 0
        ? `이 성분이 들어간 제품 ${formatCount(ingredient.productCount)}개`
        : "성분의 일반적 특성과 출처",
  });
}
