import { formatCount, formatPrice } from "@/lib/format";
import { splitAliases } from "@/lib/ingredient/display";
import type { IngredientDetail } from "@/lib/ingredient/types";
import type { ProductDetail } from "@/lib/product/types";

import { joinParts } from "./text";

/**
 * 공유 미리보기 설명(og:description) 문구 (FR-SHR-02).
 * 사람마다 다른 궁합 결과는 넣지 않고, 누구에게나 같은 상품·성분 정보만 쓴다.
 */

/** 예: "토너 · 180ml · 29,900원 | 전성분 67개와 내 피부 궁합을 pickly에서 확인해 보세요" */
export function productDescription(
  product: Pick<ProductDetail, "category" | "volume" | "price" | "ingredients">,
): string {
  const facts = joinParts([product.category.name, product.volume, formatPrice(product.price)]);
  const action =
    product.ingredients.length > 0
      ? `전성분 ${formatCount(product.ingredients.length)}개와 내 피부 궁합을 pickly에서 확인해 보세요`
      : "pickly에서 성분 정보와 내 피부 궁합을 확인해 보세요";
  return facts ? `${facts} | ${action}` : action;
}

/** 예: "Water · 다른 이름 Aqua | 이 성분이 들어간 제품 29개를 pickly에서 확인해 보세요" */
export function ingredientDescription(
  ingredient: Pick<IngredientDetail, "standardName" | "inciName" | "aliases" | "productCount">,
): string {
  // 표준명·영문명과 같은 이름과 중복은 빼고(화면의 '다른 이름'과 같은 기준) 최대 3개
  const aliases = splitAliases(ingredient.aliases, [ingredient.standardName, ingredient.inciName], 3).shown;
  const facts = joinParts([ingredient.inciName, aliases.length > 0 && `다른 이름 ${aliases.join(", ")}`]);
  const action =
    ingredient.productCount > 0
      ? `이 성분이 들어간 제품 ${formatCount(ingredient.productCount)}개를 pickly에서 확인해 보세요`
      : "성분의 일반적 특성을 pickly에서 확인해 보세요";
  return facts ? `${facts} | ${action}` : action;
}
