import { compatCardParts } from "@/components/product/CompatBadge";
import { ProductCard } from "@/components/product/ProductCard";
import type { RecommendationItem } from "@/lib/recommend/types";

/**
 * 추천 상품 목록 (FR-REC-02·03). 순위 순서, 카드마다 궁합 배지와 핵심 이유 한 줄.
 * 상위 20개뿐이라 한 번에 그린다 (무한 스크롤 없음).
 */
export function RecommendList({ items }: { items: RecommendationItem[] }) {
  return (
    <ol aria-label="추천 제품" className="mt-4 flex flex-col gap-4 px-screen">
      {items.map((item) => {
        const parts = compatCardParts({ productId: item.product.id, badge: item.badge, reason: item.reason });
        return (
          <li key={item.product.id} className="flex flex-col gap-1.5">
            <p className="text-xs font-bold text-brand">{item.rank}위</p>
            <ProductCard product={item.product} badge={parts.badge} note={parts.note} />
          </li>
        );
      })}
    </ol>
  );
}
