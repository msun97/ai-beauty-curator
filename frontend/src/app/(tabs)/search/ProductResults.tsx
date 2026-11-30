"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, useTransition } from "react";

import { ProductCard } from "@/components/product/ProductCard";
import { Button } from "@/components/ui/Button";
import { Chip } from "@/components/ui/Chip";
import { Icon } from "@/components/ui/Icon";
import { Toggle } from "@/components/ui/Toggle";
import { describeError } from "@/lib/api/errors";
import { loginPath } from "@/lib/auth/nextPath";
import { activeFilterCount, searchPagePath, type SearchParams } from "@/lib/search/params";
import { searchApi } from "@/lib/search/searchApi";
import type { Category, ProductCard as ProductCardData, SearchResult } from "@/lib/search/types";

import { FilterSheet } from "./FilterSheet";

type ProductResultsProps = {
  params: SearchParams;
  initial: SearchResult;
  categories: Category[];
  /** 비회원이 "기피 성분 제외"를 요청해 필터를 빼고 보여주는 중 */
  loginRequired: boolean;
};

/**
 * 제품 탭 (FR-SRC-01~03).
 * - 필터(카테고리 칩, 정렬·브랜드·가격 시트, 기피 성분 제외)를 바꾸면 주소를 바꿔 서버가 첫 페이지를 다시 그린다.
 * - 아래로 내려 끝에 닿으면 다음 페이지를 이어 불러온다. 같은 자리의 "더 보기" 버튼으로도 불러올 수 있다.
 * - 결과가 없으면 안내와 함께, 성분 결과가 있으면 성분 탭을, 둘 다 없으면 인기 제품을 보여준다.
 */
export function ProductResults({ params, initial, categories, loginRequired }: ProductResultsProps) {
  const router = useRouter();
  const [pending, startTransition] = useTransition();
  const [items, setItems] = useState<ProductCardData[]>(initial.products.items);
  const [page, setPage] = useState(initial.products.page);
  const [hasNext, setHasNext] = useState(initial.products.hasNext);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [sheetOpen, setSheetOpen] = useState(false);
  const sentinel = useRef<HTMLDivElement>(null);
  const filterCount = activeFilterCount(params);

  function navigate(next: Partial<SearchParams>) {
    startTransition(() => router.replace(searchPagePath({ ...params, ...next }), { scroll: false }));
  }

  async function loadMore() {
    if (loadingMore || !hasNext) return;
    setLoadingMore(true);
    setLoadError(null);
    try {
      const result = await searchApi.search(params, page + 1);
      setItems((prev) => {
        const seen = new Set(prev.map((p) => p.id));
        return [...prev, ...result.products.items.filter((p) => !seen.has(p.id))];
      });
      setPage(result.products.page);
      setHasNext(result.products.hasNext);
    } catch (e) {
      setLoadError(describeError(e).message);
    } finally {
      setLoadingMore(false);
    }
  }

  // 목록 끝이 화면에 들어오면 다음 페이지 (오류가 났으면 버튼으로 다시 시도)
  const loadMoreRef = useRef(loadMore);
  useEffect(() => {
    loadMoreRef.current = loadMore;
  });
  useEffect(() => {
    const target = sentinel.current;
    if (!target || !hasNext || loadError) return;
    const observer = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) void loadMoreRef.current();
      },
      { rootMargin: "300px" },
    );
    observer.observe(target);
    return () => observer.disconnect();
  }, [hasNext, loadError]);

  const empty = items.length === 0;
  const filtered = params.category !== null || filterCount > 0 || params.excludeAvoided;

  return (
    <section aria-label="제품 검색 결과" aria-busy={pending} className="mt-3">
      <div className="-mx-screen flex items-center gap-2 overflow-x-auto px-screen pb-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
        <Chip
          selected={filterCount > 0 || params.sort !== "POPULAR"}
          onClick={() => setSheetOpen(true)}
          aria-haspopup="dialog"
        >
          <Icon name="sliders" size={16} />
          필터
          {filterCount > 0 && <span className="font-display">{filterCount}</span>}
        </Chip>
        <Toggle checked={params.excludeAvoided} onChange={(checked) => navigate({ excludeAvoided: checked })}>
          기피 성분 제외
        </Toggle>
      </div>
      {categories.length > 0 && (
        <div
          role="group"
          aria-label="카테고리"
          className="-mx-screen mt-1 flex gap-2 overflow-x-auto px-screen pb-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
        >
          <Chip selected={params.category === null} onClick={() => navigate({ category: null })}>
            전체
          </Chip>
          {categories.map((category) => (
            <Chip
              key={category.code}
              selected={params.category === category.code}
              onClick={() =>
                navigate({
                  category: params.category === category.code ? null : category.code,
                })
              }
            >
              {category.name}
            </Chip>
          ))}
        </div>
      )}

      {loginRequired && (
        <p
          role="status"
          className="mt-3 flex flex-wrap items-center gap-x-2 rounded-md bg-brand-tint px-4 py-3 text-sm text-ink"
        >
          기피 성분 제외는 로그인하면 쓸 수 있어요.
          <Link
            href={loginPath(searchPagePath({ ...params, excludeAvoided: true }))}
            className="font-bold text-brand underline underline-offset-2"
          >
            로그인하기
          </Link>
        </p>
      )}

      <div className={`mt-4 transition-opacity ${pending ? "opacity-50" : ""}`}>
        {empty ? (
          <EmptyProducts
            query={params.q}
            filtered={filtered}
            initial={initial}
            onReset={() =>
              navigate({
                category: null,
                brandId: null,
                minPrice: null,
                maxPrice: null,
                excludeAvoided: false,
                sort: "POPULAR",
              })
            }
            params={params}
          />
        ) : (
          <>
            <p aria-live="polite" className="mb-3 text-sm text-muted">
              <b className="text-ink">‘{params.q}’</b> 검색 결과예요
            </p>
            <ul className="flex flex-col gap-3">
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
      </div>

      <FilterSheet
        open={sheetOpen}
        onClose={() => setSheetOpen(false)}
        params={params}
        onApply={(next) => {
          setSheetOpen(false);
          navigate(next);
        }}
      />
    </section>
  );
}

type EmptyProductsProps = {
  query: string;
  filtered: boolean;
  initial: SearchResult;
  params: SearchParams;
  onReset: () => void;
};

/** 제품 결과가 없을 때 (FR-SRC-03) */
function EmptyProducts({ query, filtered, initial, params, onReset }: EmptyProductsProps) {
  return (
    <div>
      <div className="rounded-card bg-surface-muted px-5 py-7 text-center">
        <Icon name="search" size={28} className="mx-auto text-subtle" />
        <p className="mt-3 text-base font-bold text-ink break-keep">‘{query}’에 맞는 제품이 없어요</p>
        <p className="mt-1.5 text-sm text-muted break-keep">
          {filtered ? "필터를 바꾸거나 해제해 보세요." : "검색어의 철자를 확인하거나, 더 짧은 단어로 검색해 보세요."}
        </p>
        <div className="mt-4 flex flex-col items-center gap-2">
          {filtered && (
            <Button variant="secondary" onClick={onReset}>
              필터 모두 해제
            </Button>
          )}
          {initial.ingredients.length > 0 && (
            <Link
              href={searchPagePath({ ...params, tab: "ingredients" })}
              replace
              className="inline-flex min-h-11 items-center text-sm font-bold text-brand underline underline-offset-2"
            >
              성분 {initial.ingredients.length}개를 찾았어요. 성분 결과 보기
            </Link>
          )}
        </div>
      </div>
      {initial.suggestions.length > 0 && (
        <section aria-labelledby="search-suggestions" className="mt-7">
          <h2 id="search-suggestions" className="mb-3 text-base font-bold">
            이런 제품은 어때요?
          </h2>
          <ul className="flex flex-col gap-3">
            {initial.suggestions.map((product) => (
              <li key={product.id}>
                <ProductCard product={product} />
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
