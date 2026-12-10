import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";

import { ProductForm } from "../ProductForm";

export const metadata: Metadata = { title: "상품 수정" };

/** 주소의 상품 번호는 요청마다 다르므로 Suspense 안에서 읽는다 (cacheComponents) */
export default function EditProductPage({ params }: PageProps<"/admin/products/[productId]">) {
  return (
    <Suspense>
      <EditProduct params={params} />
    </Suspense>
  );
}

async function EditProduct({ params }: { params: PageProps<"/admin/products/[productId]">["params"] }) {
  const { productId } = await params;
  const id = Number(productId);
  if (!Number.isSafeInteger(id) || id <= 0) notFound();
  return <ProductForm key={id} productId={id} />;
}
