import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";

import { parseId } from "@/lib/product/display";
import { getProduct } from "@/lib/product/getProduct";

import { ProductView } from "./ProductView";

/** 브라우저 탭 제목: "브랜드 상품명". 공유 미리보기(OG)는 별도 작업에서 붙인다 */
export async function generateMetadata({ params }: PageProps<"/products/[productId]">): Promise<Metadata> {
  const id = parseId((await params).productId);
  const product = id === null ? null : await getProduct(id).catch(() => null);
  return { title: product ? `${product.brand.name} ${product.name}` : "상품" };
}

/**
 * 상품 상세 (FR-PRD-02, 03). 주소(params)를 읽는 부분은 <Suspense> 안에 둬서 화면 뼈대가 바로 보이게 한다.
 * 궁합 결과·리뷰 요약·대안 추천·북마크·비교 담기는 각 기능의 API가 생기는 주차에 추가한다.
 */
export default function ProductPage(props: PageProps<"/products/[productId]">) {
  return (
    <Suspense fallback={<ProductSkeleton />}>
      <ProductContent params={props.params} />
    </Suspense>
  );
}

async function ProductContent({ params }: Pick<PageProps<"/products/[productId]">, "params">) {
  const id = parseId((await params).productId);
  if (id === null) notFound();
  const product = await getProduct(id);
  if (!product) notFound();
  return <ProductView product={product} />;
}

function ProductSkeleton() {
  return (
    <main aria-busy="true" aria-label="상품 정보를 불러오는 중" className="flex flex-1 flex-col gap-4 px-screen pt-2">
      <div className="aspect-[4/3] animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
      <div className="h-5 w-1/3 animate-pulse rounded-sm bg-surface-muted motion-reduce:animate-none" />
      <div className="h-7 w-3/4 animate-pulse rounded-sm bg-surface-muted motion-reduce:animate-none" />
      <div className="h-24 animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
    </main>
  );
}
