import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";

import { productDescription } from "@/lib/og/describe";
import { parseId } from "@/lib/product/display";
import { OPEN_GRAPH_BASE } from "@/lib/site";
import { getProduct } from "@/lib/product/getProduct";

import { ProductView } from "./ProductView";

/**
 * 탭 제목과 공유 미리보기 (FR-SHR-02): 제목 "브랜드 상품명", 설명은 카테고리·용량·가격·전성분 수.
 * 미리보기 이미지는 같은 폴더의 opengraph-image.tsx가 만든다.
 */
export async function generateMetadata({ params }: PageProps<"/products/[productId]">): Promise<Metadata> {
  const id = parseId((await params).productId);
  const product = id === null ? null : await getProduct(id).catch(() => null);
  if (!product) return { title: "상품" };
  const title = `${product.brand.name} ${product.name}`;
  const description = productDescription(product);
  const path = `/products/${product.id}`;
  return {
    title,
    description,
    alternates: { canonical: path },
    openGraph: { ...OPEN_GRAPH_BASE, title, description, url: path },
    // 페이지의 twitter 설정은 루트 설정을 통째로 바꾸므로 카드 형식도 다시 지정한다
    twitter: { card: "summary_large_image", title, description },
  };
}

/**
 * 상품 상세 (FR-PRD-02, 03). 주소(params)를 읽는 부분은 <Suspense> 안에 둬서 화면 뼈대가 바로 보이게 한다.
 * 리뷰 AI 요약은 본문(ProductView)에서 따로 불러와, 실패해도 상품 정보는 그대로 보인다.
 * 대안 추천은 그 기능의 API가 생기는 주차에 추가한다.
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
