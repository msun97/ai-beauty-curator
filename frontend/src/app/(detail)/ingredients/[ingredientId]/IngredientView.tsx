import { Suspense } from "react";

import { Icon } from "@/components/ui/Icon";
import { ShareButton } from "@/components/ui/ShareButton";
import { TraceId } from "@/components/ui/TraceId";
import { describeError } from "@/lib/api/errors";
import { loadBadgeState } from "@/lib/compat/badges.server";
import { splitAliases } from "@/lib/ingredient/display";
import { getIngredientProducts } from "@/lib/ingredient/getIngredient";
import { parseSort } from "@/lib/ingredient/paths";
import { formatDate, safeExternalUrl } from "@/lib/product/display";
import type { IngredientDetail } from "@/lib/ingredient/types";
import { loadPreferenceState } from "@/lib/search/preferences.server";
import type { Page, ProductCard, ProductSort } from "@/lib/search/types";

import { AliasList } from "./AliasList";
import { IngredientProducts } from "./IngredientProducts";
import { PreferenceActions } from "./PreferenceActions";

type IngredientViewProps = {
  ingredient: IngredientDetail;
  searchParams: Record<string, string | string[] | undefined>;
};

/**
 * 성분 상세 본문 (FR-ING-01~03).
 * 이름 → 일반적 특성 → 내 선호·기피 → 출처 → 이 성분이 들어간 제품 순서로 보여준다.
 */
export function IngredientView({ ingredient, searchParams }: IngredientViewProps) {
  const sort = parseSort(searchParams.sort);
  return (
    <main className="flex w-full min-w-0 flex-1 flex-col px-screen pt-4">
      <IngredientName ingredient={ingredient} />
      <IngredientDescription description={ingredient.description} />
      {/* 성분 정보는 캐시해 바로 보이고, 사람마다 다른 선호·기피 상태는 뒤이어 불러온다 */}
      <Suspense
        fallback={
          <div
            aria-busy="true"
            aria-label="내 성분 설정을 불러오는 중"
            className="mt-6 h-[124px] animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none"
          />
        }
      >
        <MyPreference ingredient={ingredient} />
      </Suspense>
      <IngredientSource source={ingredient.source} />
      <Suspense
        key={sort}
        fallback={
          <div
            aria-busy="true"
            aria-label="이 성분이 들어간 제품을 불러오는 중"
            className="mt-10 h-64 animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none"
          />
        }
      >
        <ProductsSection ingredient={ingredient} sort={sort} />
      </Suspense>
    </main>
  );
}

/** 표준명(제목), 영문(INCI)명, 다른 이름 */
function IngredientName({ ingredient }: { ingredient: IngredientDetail }) {
  const aliases = splitAliases(ingredient.aliases, [ingredient.standardName, ingredient.inciName]);
  return (
    <section aria-labelledby="ingredient-name">
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          <p className="text-sm text-muted">성분</p>
          <h1 id="ingredient-name" className="mt-0.5 text-2xl font-bold [overflow-wrap:anywhere] break-keep text-ink">
            {ingredient.standardName}
          </h1>
          {ingredient.inciName && (
            <p lang="en" className="mt-1 font-display text-sm [overflow-wrap:anywhere] text-muted">
              {ingredient.inciName}
            </p>
          )}
        </div>
        <ShareButton title={`${ingredient.standardName} 성분 정보`} />
      </div>
      <AliasList shown={aliases.shown} hidden={aliases.hidden} />
    </section>
  );
}

/**
 * 일반적 특성 (FR-ING-01, 03). 개인의 실제 반응은 다를 수 있다는 안내를 늘 함께 보여준다.
 * 성분의 위험도를 판정하는 표현은 쓰지 않는다 (설명은 출처의 문구 그대로).
 */
function IngredientDescription({ description }: { description: string | null }) {
  return (
    <section aria-labelledby="ingredient-description" className="mt-6 rounded-card bg-surface-muted px-5 py-5">
      <h2 id="ingredient-description" className="text-base font-bold">
        일반적 특성
      </h2>
      <p className="mt-2 text-sm whitespace-pre-line text-ink">
        {description ?? <span className="text-muted">아직 이 성분의 설명이 없어요.</span>}
      </p>
      <p className="mt-3 flex items-start gap-1.5 text-xs text-muted">
        <Icon name="info" size={14} className="mt-0.5 shrink-0" />
        일반적인 성분 특성이며, 개인의 반응은 다를 수 있어요.
      </p>
    </section>
  );
}

async function MyPreference({ ingredient }: { ingredient: IngredientDetail }) {
  return (
    <PreferenceActions
      ingredientId={ingredient.id}
      name={ingredient.standardName}
      state={await loadPreferenceState()}
    />
  );
}

/** 성분 정보의 출처와 확인일 (FR-ING-01, NFR-LEG-02). 출처 주소는 새 창으로 연다 */
function IngredientSource({ source }: { source: IngredientDetail["source"] }) {
  const verifiedAt = formatDate(source.verifiedAt);
  const url = safeExternalUrl(source.url);
  if (!source.name && !verifiedAt) return null;
  return (
    <p className="mt-4 text-xs text-muted">
      정보 출처{" "}
      {url ? (
        <a href={url} target="_blank" rel="noopener noreferrer" className="underline underline-offset-2 hover:text-ink">
          {source.name ?? "출처 보기"}
          <span className="sr-only"> (새 창)</span>
        </a>
      ) : (
        source.name
      )}
      {verifiedAt && <span> · {verifiedAt} 확인</span>}
    </p>
  );
}

/**
 * 포함 제품 첫 페이지는 서버에서(몇 분 캐시), 다음 페이지는 브라우저에서 이어 불러온다.
 * 궁합 배지는 사람마다 달라 캐시하지 않고 첫 페이지 상품으로 따로 부른다 (FR-TRD-05).
 * 목록만 못 불러온 경우 성분 정보는 그대로 두고 이 자리에만 오류를 알린다.
 */
async function ProductsSection({ ingredient, sort }: { ingredient: IngredientDetail; sort: ProductSort }) {
  let initial: Page<ProductCard>;
  try {
    initial =
      ingredient.productCount === 0
        ? { items: [], page: 0, size: 0, hasNext: false }
        : await getIngredientProducts(ingredient.id, sort);
  } catch (e) {
    const { message, traceId } = describeError(e);
    return (
      <section aria-labelledby="ingredient-products" className="mt-10">
        <h2 id="ingredient-products" className="text-lg font-bold">
          이 성분이 들어간 제품
        </h2>
        <div role="alert" className="mt-3 rounded-md bg-surface-muted px-4 py-4 text-sm">
          <p className="text-ink">제품 목록을 불러오지 못했어요. {message}</p>
          <TraceId value={traceId} className="mt-1" />
          <a
            href={`/ingredients/${ingredient.id}${sort === "POPULAR" ? "" : `?sort=${sort}`}`}
            className="mt-2 inline-flex min-h-11 items-center font-bold text-brand underline underline-offset-2"
          >
            다시 시도
          </a>
        </div>
      </section>
    );
  }
  const badgeIds = initial.items.map((p) => p.id);
  const badgeState = await loadBadgeState(badgeIds);
  return (
    <IngredientProducts
      key={sort}
      ingredientId={ingredient.id}
      name={ingredient.standardName}
      productCount={ingredient.productCount}
      sort={sort}
      initial={initial}
      badgeState={badgeState}
      badgeIds={badgeIds}
    />
  );
}
