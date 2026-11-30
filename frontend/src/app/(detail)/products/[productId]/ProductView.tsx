import { formatPrice } from "@/lib/format";
import { SKIN_TYPE_LABEL } from "@/lib/product/display";
import type { ProductDetail } from "@/lib/product/types";

/**
 * 상품 상세 본문 (FR-PRD-02).
 * 기본 정보 → 데이터 상태 → 전성분 → 출처 순서로 보여준다.
 */
export function ProductView({ product }: { product: ProductDetail }) {
  return (
    <main className="flex flex-1 flex-col px-screen pt-2">
      <ProductSummary product={product} />
    </main>
  );
}

/** 이미지 자리, 브랜드·카테고리·용량, 상품명, 가격, 적합 피부 타입과 고민 */
function ProductSummary({ product }: { product: ProductDetail }) {
  const price = formatPrice(product.price);
  const meta = [product.category.name, product.volume].filter(Boolean).join(" · ");
  return (
    <section aria-labelledby="product-name">
      <div className="relative flex aspect-[4/3] items-center justify-center overflow-hidden rounded-card bg-brand-tint">
        {product.imageUrl ? (
          // 외부 판매처 이미지라 도메인을 미리 알 수 없어 next/image 대신 img를 쓴다
          // eslint-disable-next-line @next/next/no-img-element
          <img src={product.imageUrl} alt="" className="absolute inset-0 size-full object-cover" />
        ) : (
          <span aria-hidden="true" className="font-display text-5xl font-bold text-brand/60">
            {Array.from(product.brand.name)[0]}
          </span>
        )}
      </div>

      <div className="mt-5">
        <p className="text-sm text-muted">
          <span className="font-medium text-ink">{product.brand.name}</span>
          {meta && <span> · {meta}</span>}
        </p>
        <h1 id="product-name" className="mt-1 text-2xl font-bold break-keep text-ink">
          {product.name}
        </h1>
        <p className="mt-2 text-lg font-bold text-ink">
          {price ?? <span className="text-base font-normal text-muted">가격 정보 없음</span>}
        </p>
      </div>

      {(product.skinTypes.length > 0 || product.concerns.length > 0) && (
        <dl className="mt-4 flex flex-col gap-2 text-sm">
          {product.skinTypes.length > 0 && (
            <div className="flex gap-3">
              <dt className="w-14 shrink-0 text-muted">피부 타입</dt>
              <dd className="text-ink">{product.skinTypes.map((t) => SKIN_TYPE_LABEL[t]).join(" · ")}</dd>
            </div>
          )}
          {product.concerns.length > 0 && (
            <div className="flex gap-3">
              <dt className="w-14 shrink-0 pt-0.5 text-muted">피부 고민</dt>
              <dd>
                <ul className="flex flex-wrap gap-1.5">
                  {product.concerns.map((c) => (
                    <li key={c.code} className="rounded-sm bg-surface-muted px-2 py-0.5 text-ink">
                      {c.name}
                    </li>
                  ))}
                </ul>
              </dd>
            </div>
          )}
        </dl>
      )}

      {product.description && (
        <p className="mt-4 text-sm whitespace-pre-line text-ink">{product.description}</p>
      )}
    </section>
  );
}
