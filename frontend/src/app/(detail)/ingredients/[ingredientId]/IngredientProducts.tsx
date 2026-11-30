"use client";

import { usePathname, useRouter } from "next/navigation";
import { useTransition } from "react";

import { ProductCard } from "@/components/product/ProductCard";
import { useProductPages } from "@/components/product/useProductPages";
import { Button } from "@/components/ui/Button";
import { Chip } from "@/components/ui/Chip";
import { formatCount } from "@/lib/format";
import { ingredientApi } from "@/lib/ingredient/ingredientApi";
import type { Page, ProductCard as ProductCardData, ProductSort } from "@/lib/search/types";

const SORT_OPTIONS: { value: ProductSort; label: string }[] = [
  { value: "POPULAR", label: "인기순" },
  { value: "LATEST", label: "최신순" },
  { value: "PRICE_ASC", label: "낮은 가격순" },
  { value: "PRICE_DESC", label: "높은 가격순" },
];

type IngredientProductsProps = {
  ingredientId: number;
  name: string;
  productCount: number;
  sort: ProductSort;
  initial: Page<ProductCardData>;
};

/**
 * 이 성분이 들어간 제품 (FR-ING-01). 정렬은 주소(?sort=)에 담아 뒤로 가기·공유해도 같게 보인다.
 * 아래로 내리면 다음 페이지를 이어 불러온다 (검색 제품 탭과 같은 useProductPages).
 * 궁합 배지는 5주차 궁합 API가 생기면 카드에 붙인다.
 */
export function IngredientProducts({ ingredientId, name, productCount, sort, initial }: IngredientProductsProps) {
  const router = useRouter();
  const pathname = usePathname();
  const [pending, startTransition] = useTransition();
  const { items, hasNext, loadingMore, loadError, loadMore, sentinel } = useProductPages(initial, (page) =>
    ingredientApi.products(ingredientId, sort, page),
  );

  function changeSort(next: ProductSort) {
    if (next === sort) return;
    const href = next === "POPULAR" ? pathname : `${pathname}?sort=${next}`;
    startTransition(() => router.replace(href, { scroll: false }));
  }

  return (
    <section aria-labelledby="ingredient-products" aria-busy={pending} className="mt-10">
      <h2 id="ingredient-products" className="text-lg font-bold">
        이 성분이 들어간 제품 <span className="font-display text-brand">{formatCount(productCount)}</span>
      </h2>

      {productCount === 0 ? (
        <p className="mt-3 rounded-md bg-surface-muted px-4 py-4 text-sm text-muted">
          {name}이(가) 들어간 제품이 아직 없어요.
        </p>
      ) : (
        <>
          <div
            role="group"
            aria-label="정렬"
            className="-mx-screen mt-3 flex gap-2 overflow-x-auto px-screen pb-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
          >
            {SORT_OPTIONS.map((option) => (
              <Chip key={option.value} selected={sort === option.value} onClick={() => changeSort(option.value)}>
                {option.label}
              </Chip>
            ))}
          </div>
          <ul className={`mt-3 flex flex-col gap-3 transition-opacity ${pending ? "opacity-50" : ""}`}>
            {items.map((product) => (
              <li key={product.id}>
                <ProductCard product={product} />
              </li>
            ))}
          </ul>
          <div ref={sentinel} className="mt-4 flex flex-col items-center gap-2">
            {loadError && (
              <p role="alert" className="text-sm text-danger">
                {loadError}
              </p>
            )}
            {hasNext && (
              <Button variant="secondary" loading={loadingMore} onClick={loadMore} className="w-full">
                {loadError ? "다시 시도" : "더 보기"}
              </Button>
            )}
          </div>
        </>
      )}
    </section>
  );
}
