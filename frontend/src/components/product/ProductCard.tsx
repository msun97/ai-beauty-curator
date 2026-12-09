import Link from "next/link";
import type { ReactNode } from "react";

import { Icon } from "@/components/ui/Icon";
import { formatPrice } from "@/lib/format";
import type { ProductCard as ProductCardData } from "@/lib/search/types";

type ProductCardProps = {
  product: ProductCardData;
  /** 궁합 배지 자리 (브랜드 줄 오른쪽) */
  badge?: ReactNode;
  /** 카드 아래쪽에 덧붙이는 줄 (궁합 이유, 트렌드 순위 근거 등) */
  note?: ReactNode;
};

/**
 * 제품 카드 (가로형: 왼쪽 이미지, 오른쪽 정보). 검색 결과·성분별 상품 목록·트렌드 피드에서 쓴다.
 * 카드 전체가 상품 상세로 가는 링크다. 상품 이미지는 출처 이용 조건상 쓰지 않는 경우가 많아,
 * 없으면 브랜드 첫 글자로 자리를 채운다.
 */
export function ProductCard({ product, badge, note }: ProductCardProps) {
  const price = formatPrice(product.price);
  return (
    <Link
      href={`/products/${product.id}`}
      className="grid grid-cols-[96px_1fr] overflow-hidden rounded-card border border-line bg-surface shadow-soft transition-colors hover:border-line-strong focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
    >
      <div className="relative flex min-h-[112px] items-center justify-center bg-brand-tint">
        {product.imageUrl ? (
          // 외부 판매처 이미지라 도메인을 미리 알 수 없어 next/image 대신 img를 쓴다
          // eslint-disable-next-line @next/next/no-img-element
          <img src={product.imageUrl} alt="" className="absolute inset-0 size-full object-cover" loading="lazy" />
        ) : (
          <span aria-hidden="true" className="font-display text-2xl font-bold text-brand/70">
            {Array.from(product.brandName)[0]}
          </span>
        )}
      </div>
      <div className="flex min-w-0 flex-col gap-1 px-4 py-3.5">
        <div className="flex items-center justify-between gap-2">
          <span className="truncate text-xs text-muted">{product.brandName}</span>
          {badge}
        </div>
        <h3 className="line-clamp-2 text-base font-bold break-keep text-ink">{product.name}</h3>
        <p className="text-sm text-ink">
          {price ?? <span className="text-muted">가격 정보 없음</span>}
          {product.volume && <span className="text-muted"> · {product.volume}</span>}
        </p>
        {!product.dataSufficient && (
          <p className="mt-0.5 inline-flex items-center gap-1 self-start rounded-sm bg-badge-lack-bg px-2 py-0.5 text-xs text-badge-lack">
            <Icon name="info" size={13} />
            성분 정보 부족
          </p>
        )}
        {note}
      </div>
    </Link>
  );
}
