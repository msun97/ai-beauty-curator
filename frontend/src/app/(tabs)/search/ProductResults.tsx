"use client";

import { ProductCard } from "@/components/product/ProductCard";
import type { SearchParams } from "@/lib/search/params";
import type { SearchResult } from "@/lib/search/types";

type ProductResultsProps = { params: SearchParams; initial: SearchResult; loginRequired: boolean };

/** 제품 탭: 제품 카드 목록 (필터·이어 불러오기·빈 결과는 다음 단계에서 채운다) */
export function ProductResults({ initial }: ProductResultsProps) {
  return (
    <section aria-label="제품 검색 결과" className="mt-4">
      <ul className="flex flex-col gap-3">
        {initial.products.items.map((product) => (
          <li key={product.id}>
            <ProductCard product={product} />
          </li>
        ))}
      </ul>
    </section>
  );
}
