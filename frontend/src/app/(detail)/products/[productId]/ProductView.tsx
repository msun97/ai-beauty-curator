import type { ProductDetail } from "@/lib/product/types";

/** 상품 상세 본문 (영역은 다음 단계에서 채운다) */
export function ProductView({ product }: { product: ProductDetail }) {
  return (
    <main className="flex flex-1 flex-col px-screen pt-2">
      <p className="text-sm text-muted">{product.brand.name}</p>
      <h1 className="text-2xl font-bold">{product.name}</h1>
    </main>
  );
}
