"use client";

import Link from "next/link";
import { useCallback, useState, type FormEvent } from "react";

import { AdminCard, AdminPageHeader, Badge, EmptyState, TableSkeleton, formatDateTime, formatPrice } from "@/components/admin/AdminUi";
import { usePagedList } from "@/components/admin/usePagedList";
import { Button, buttonClassName } from "@/components/ui/Button";
import { FormAlert } from "@/components/ui/FormAlert";
import { Icon } from "@/components/ui/Icon";
import { adminApi } from "@/lib/admin/adminApi";
import { ADMIN_NEW_PRODUCT_PATH, adminProductPath } from "@/lib/admin/paths";
import type { AdminProductSummary } from "@/lib/admin/types";

/** 상품 목록: 최근 수정한 상품부터, 상품명·브랜드 검색 */
export function ProductList() {
  const [input, setInput] = useState("");
  const [query, setQuery] = useState("");
  const fetchPage = useCallback((page: number) => adminApi.products({ query, page }), [query]);
  const { items, hasNext, error, loadingMore, loadMore } = usePagedList<AdminProductSummary>(fetchPage);

  function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setQuery(input.trim());
  }

  return (
    <>
      <AdminPageHeader
        title="상품 관리"
        description="상품을 등록하고 고쳐요. 바꾼 내용은 서비스 화면에 몇 분 안에 반영돼요."
        actions={
          <Link href={ADMIN_NEW_PRODUCT_PATH} className={buttonClassName("primary")}>
            상품 등록
          </Link>
        }
      />
      <AdminCard>
        <form onSubmit={search} role="search" className="mb-4 flex gap-2">
          <label htmlFor="product-search" className="sr-only">
            상품 검색
          </label>
          <input
            id="product-search"
            type="search"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder="상품명 또는 브랜드"
            className="h-11 w-full max-w-sm rounded-md border border-line-strong bg-surface px-4 text-input text-ink placeholder:text-muted focus:border-brand focus:ring-2 focus:ring-brand/20 focus:outline-none"
          />
          <Button type="submit" variant="secondary" className="min-h-11">
            <Icon name="search" size={18} />
            검색
          </Button>
        </form>
        {error && <FormAlert message={error.message} traceId={error.traceId} />}
        {items === null ? (
          <TableSkeleton label="상품 목록을 불러오는 중" />
        ) : items.length === 0 ? (
          <EmptyState
            message={query ? `"${query}"에 맞는 상품이 없어요.` : "아직 등록한 상품이 없어요."}
            action={
              <Link href={ADMIN_NEW_PRODUCT_PATH} className={buttonClassName("secondary", "min-h-11")}>
                상품 등록하기
              </Link>
            }
          />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[720px] text-left text-sm">
              <thead className="border-b border-line text-xs text-muted">
                <tr>
                  <th scope="col" className="py-2 pr-4 font-medium">상품</th>
                  <th scope="col" className="py-2 pr-4 font-medium">카테고리</th>
                  <th scope="col" className="py-2 pr-4 text-right font-medium">가격</th>
                  <th scope="col" className="py-2 pr-4 text-right font-medium">성분 매칭</th>
                  <th scope="col" className="py-2 pr-4 font-medium">상태</th>
                  <th scope="col" className="py-2 font-medium">수정일</th>
                </tr>
              </thead>
              <tbody>
                {items.map((product) => (
                  <tr key={product.id} className="border-b border-line last:border-0">
                    <td className="py-3 pr-4">
                      <Link
                        href={adminProductPath(product.id)}
                        className="flex min-h-11 flex-col justify-center rounded-xs hover:text-brand focus-visible:outline-2 focus-visible:outline-brand"
                      >
                        <span className="text-xs text-muted">{product.brand}</span>
                        <span className="line-clamp-1 font-medium text-ink">{product.name}</span>
                      </Link>
                    </td>
                    <td className="py-3 pr-4 text-muted">{product.categoryName}</td>
                    <td className="py-3 pr-4 text-right tabular-nums">{formatPrice(product.price)}</td>
                    <td className="py-3 pr-4 text-right tabular-nums">
                      {product.ingredientCount === 0 ? (
                        <span className="text-muted">전성분 없음</span>
                      ) : (
                        <span className={product.matchedCount < product.ingredientCount ? "text-danger" : "text-ink"}>
                          {product.matchedCount}/{product.ingredientCount}
                        </span>
                      )}
                    </td>
                    <td className="py-3 pr-4">
                      {product.status === "ACTIVE" ? <Badge tone="success">노출</Badge> : <Badge>숨김</Badge>}
                    </td>
                    <td className="py-3 whitespace-nowrap text-muted tabular-nums">{formatDateTime(product.updatedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {hasNext && (
          <div className="mt-4 flex justify-center">
            <Button variant="secondary" loading={loadingMore} onClick={loadMore} className="min-h-11">
              더 보기
            </Button>
          </div>
        )}
      </AdminCard>
    </>
  );
}
