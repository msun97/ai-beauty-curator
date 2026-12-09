import { Suspense } from "react";

import { Icon } from "@/components/ui/Icon";
import { loadBookmarkState } from "@/lib/bookmark/bookmark.server";
import { loadCompareOwner } from "@/lib/compare/compareList.server";
import { formatPrice } from "@/lib/format";
import { dataIssueMessages, formatDate, safeExternalUrl, SKIN_TYPE_LABEL } from "@/lib/product/display";
import type { ProductDetail } from "@/lib/product/types";

import { BookmarkButton, BookmarkButtonPlaceholder } from "./BookmarkButton";
import { CompareAction, CompareBar } from "./CompareAction";
import { CompatBox } from "./CompatBox";
import { IngredientList, IngredientListWithPreferences } from "./IngredientList";
import { ReviewSummary } from "./ReviewSummary";
import { ShareButton } from "@/components/ui/ShareButton";

/**
 * 상품 상세 본문 (FR-PRD-02).
 * 기본 정보 → 궁합 박스(데이터가 부족하면 그 안내) → 리뷰 AI 요약 → 전성분 → 출처 순서로 보여준다.
 * 화면 아래에는 비교 담기 버튼이 붙는다 (FR-CMP-01). 버튼에 가리지 않게 본문 아래를 비워 둔다.
 */
export function ProductView({ product }: { product: ProductDetail }) {
  return (
    <main className="flex w-full min-w-0 flex-1 flex-col px-screen pt-2 pb-20">
      <ProductSummary product={product} />
      {product.dataStatus.sufficient ? (
        // 궁합은 사람마다 달라 상품 정보 뒤에 이어 붙인다. 기다리는 동안은 박스 자리만 잡아 둔다
        <Suspense
          fallback={
            <div
              aria-busy="true"
              aria-label="궁합을 불러오는 중"
              className="mt-6 h-[112px] animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none"
            />
          }
        >
          <CompatBox productId={product.id} />
        </Suspense>
      ) : (
        <DataStatusNotice product={product} />
      )}
      {/* 요약은 분석 배치가 돌 때만 바뀌어 따로 캐시한다. 기다리는 동안은 자리만 잡아 둔다 */}
      <Suspense
        fallback={
          <div
            aria-busy="true"
            aria-label="리뷰 요약을 불러오는 중"
            className="mt-8 h-[180px] animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none"
          />
        }
      >
        <ReviewSummary productId={product.id} />
      </Suspense>
      {/* 상품 정보는 캐시해 바로 보이고, 사람마다 다른 선호·기피 표시는 뒤이어 입힌다 */}
      <Suspense fallback={<IngredientList ingredients={product.ingredients} preferences={null} />}>
        <IngredientListWithPreferences ingredients={product.ingredients} />
      </Suspense>
      <SourceNotice product={product} />
      {/* 회원이면 계정 목록, 아니면 브라우저 목록을 쓴다. 기다리는 동안은 버튼 자리만 잡아 둔다 */}
      <Suspense fallback={<CompareBar />}>
        <CompareActionLoader product={product} />
      </Suspense>
    </main>
  );
}

/** 북마크 버튼. 회원 여부와 저장 상태는 서버에서 확인한다 */
async function BookmarkButtonLoader({ productId }: { productId: number }) {
  return <BookmarkButton state={await loadBookmarkState(productId)} productId={productId} />;
}

/** 비교 담기 버튼. 회원 여부와 계정 목록은 서버에서 확인한다 (브라우저에서 비회원이 부르면 로그인 만료 처리로 이어진다) */
async function CompareActionLoader({ product }: { product: ProductDetail }) {
  const owner = await loadCompareOwner();
  return <CompareAction owner={owner} productId={product.id} categoryCode={product.category.code} />;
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
        <div className="flex items-start justify-between gap-2">
          <p className="pt-1 text-sm text-muted">
            <span className="font-medium text-ink">{product.brand.name}</span>
            {meta && <span> · {meta}</span>}
          </p>
          <div className="flex shrink-0">
            <ShareButton title={`${product.brand.name} ${product.name}`} productId={product.id} />
            {/* 저장 여부는 사람마다 달라 뒤이어 불러온다 */}
            <Suspense fallback={<BookmarkButtonPlaceholder />}>
              <BookmarkButtonLoader productId={product.id} />
            </Suspense>
          </div>
        </div>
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

      {product.description && <p className="mt-4 text-sm whitespace-pre-line text-ink">{product.description}</p>}
    </section>
  );
}

/**
 * 데이터 부족 안내 (FR-PRD-03). 궁합 판정 대신 왜 판단할 수 없는지 알려준다.
 * 궁합 박스 자리를 이 안내가 대신한다.
 */
function DataStatusNotice({ product }: { product: ProductDetail }) {
  return (
    <section
      aria-labelledby="data-status"
      className="mt-6 flex gap-3 rounded-card bg-badge-lack-bg px-4 py-4 text-badge-lack"
    >
      <Icon name="info" size={20} className="mt-0.5 shrink-0" />
      <div>
        <h2 id="data-status" className="text-base font-bold">
          데이터 부족
        </h2>
        <p className="mt-0.5 text-sm text-ink">성분 정보가 충분하지 않아 피부 궁합을 판단하지 않아요.</p>
        <ul className="mt-1.5 flex list-disc flex-col gap-0.5 pl-4 text-sm text-ink">
          {dataIssueMessages(product).map((message) => (
            <li key={message}>{message}</li>
          ))}
        </ul>
      </div>
    </section>
  );
}

/**
 * 상품 정보의 출처와 기준일 (FR-PRD-02, NFR-LEG-02), 가격 기준일, 정보 이용 안내.
 * 출처 주소는 새 창으로 연다.
 */
function SourceNotice({ product }: { product: ProductDetail }) {
  const collectedAt = formatDate(product.source.collectedAt);
  const priceUpdatedAt = formatDate(product.priceUpdatedAt);
  const url = safeExternalUrl(product.source.url);
  return (
    <footer className="mt-10 border-t border-line pt-5 text-xs text-muted">
      <dl className="flex flex-col gap-1">
        <div className="flex gap-2">
          <dt className="shrink-0">출처</dt>
          <dd>
            {url ? (
              <a
                href={url}
                target="_blank"
                rel="noopener noreferrer"
                className="underline underline-offset-2 hover:text-ink"
              >
                {product.source.name}
                <span className="sr-only"> (새 창)</span>
              </a>
            ) : (
              product.source.name
            )}
            {collectedAt && <span> · {collectedAt} 기준</span>}
          </dd>
        </div>
        {product.price !== null && priceUpdatedAt && (
          <div className="flex gap-2">
            <dt className="shrink-0">가격</dt>
            <dd>{priceUpdatedAt} 기준 정가 (판매처마다 다를 수 있어요)</dd>
          </div>
        )}
      </dl>
      <p className="mt-3">
        성분 정보를 바탕으로 한 참고 정보이며, 효능이나 안전성을 보장하지 않아요. 피부 반응은 사람마다 다를 수 있어요.
      </p>
    </footer>
  );
}
