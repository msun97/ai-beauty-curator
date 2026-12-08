"use client";

import Link from "next/link";

import { Icon } from "@/components/ui/Icon";
import { loginPath } from "@/lib/auth/nextPath";
import { formatCount } from "@/lib/format";
import { PREFERENCE_LABEL, preferenceOf } from "@/lib/search/preferences";
import type { IngredientPreferences, PreferenceType } from "@/lib/search/types";
import { formatRank, growthReasons } from "@/lib/trend/display";
import { trendPagePath } from "@/lib/trend/paths";
import { trendApi } from "@/lib/trend/trendApi";
import type { TrendIngredient, TrendPage } from "@/lib/trend/types";

import { LoadMoreFooter } from "./LoadMoreFooter";
import { RankMoveMark } from "./RankMoveMark";
import { useTrendPages } from "./useTrendPages";

/** 급상승 랭킹 리스트에 보여줄 개수 (나머지는 아래 카드 피드에서) */
const RANK_LIST_COUNT = 5;

type IngredientTrendProps = {
  initial: TrendPage<TrendIngredient>;
  /** 내 선호·기피 성분. 비회원이면 null */
  preferences: IngredientPreferences | null;
  /** 비회원일 때만 true. 불러오지 못한 회원에게는 로그인 안내를 띄우지 않는다 */
  showLoginPrompt: boolean;
};

/**
 * 성분 탭 (FR-TRD-01·02·05).
 * - 이번 주 급상승 성분: 순위, 성분명, 증가율 근거, 순위 변동
 * - 지금 주목받는 성분: 일반적 특성 한 줄, 포함 제품 수, 내가 등록한 성분이면 "내 기피 성분"·"내 선호 성분" 태그.
 *   누르면 성분 상세(특성과 인기 제품, 궁합 배지)로 간다. 끝에 닿으면 이어 불러온다
 */
export function IngredientTrend({ initial, preferences, showLoginPrompt }: IngredientTrendProps) {
  const { items, hasNext, loadingMore, loadError, loadMore, sentinel } = useTrendPages(
    initial,
    (page, snapshotId) => trendApi.ingredients(page, snapshotId),
    (item) => item.ingredient.id,
  );
  const top = initial.items.slice(0, RANK_LIST_COUNT);

  return (
    <>
      <section aria-labelledby="ingredient-rank-heading" className="mt-6 px-screen">
        <p className="font-display text-2xs font-bold tracking-widest text-brand">WEEKLY INGREDIENT</p>
        <h2 id="ingredient-rank-heading" className="mt-1 text-lg font-bold">
          이번 주 급상승 성분
        </h2>
        <ol className="mt-3 flex flex-col divide-y divide-line rounded-card border border-line bg-surface shadow-soft">
          {top.map((item) => (
            <li key={item.ingredient.id}>
              <RankRow item={item} />
            </li>
          ))}
        </ol>
      </section>

      <section aria-labelledby="ingredient-feed-heading" className="mt-8 px-screen">
        <p className="font-display text-2xs font-bold tracking-widest text-brand">TRENDING NOW</p>
        <h2 id="ingredient-feed-heading" className="mt-1 text-lg font-bold">
          지금 주목받는 성분
        </h2>
        {showLoginPrompt && (
          <p className="mt-3 flex flex-wrap items-center gap-x-2 rounded-md bg-brand-tint px-4 py-3 text-sm text-ink">
            로그인하면 내 기피·선호 성분을 표시해 드려요.
            <Link href={loginPath(trendPagePath("ingredients"))} className="font-bold text-brand underline underline-offset-2">
              로그인하기
            </Link>
          </p>
        )}
        <ul className="mt-3 flex flex-col gap-3">
          {items.map((item) => (
            <li key={item.ingredient.id}>
              <IngredientCard item={item} preference={preferenceOf(preferences, item.ingredient.id)} />
            </li>
          ))}
        </ul>
        <LoadMoreFooter
          sentinel={sentinel}
          hasNext={hasNext}
          loadingMore={loadingMore}
          loadError={loadError}
          onRetry={() => void loadMore()}
        />
      </section>
    </>
  );
}

function RankRow({ item }: { item: TrendIngredient }) {
  const { ingredient, rank } = item;
  const reasons = growthReasons(rank);
  return (
    <Link
      href={`/ingredients/${ingredient.id}`}
      className="flex min-h-14 items-center gap-3 px-4 py-3 focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brand"
    >
      <b className="w-7 shrink-0 font-display text-lg text-brand">
        <span className="sr-only">{rank.rank}위</span>
        <span aria-hidden="true">{formatRank(rank.rank)}</span>
      </b>
      <span className="min-w-0 flex-1">
        <strong className="block truncate text-base text-ink">{ingredient.standardName}</strong>
        {reasons.length > 0 && <small className="block truncate text-xs text-muted">{reasons.join(" · ")}</small>}
      </span>
      <RankMoveMark rank={rank} className="shrink-0" />
    </Link>
  );
}

function IngredientCard({ item, preference }: { item: TrendIngredient; preference: PreferenceType | null }) {
  const { ingredient, rank } = item;
  return (
    <Link
      href={`/ingredients/${ingredient.id}`}
      className="flex items-center gap-3 rounded-card border border-line bg-surface px-4 py-4 shadow-soft transition-colors hover:border-line-strong focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
    >
      <span
        aria-hidden="true"
        className="flex size-10 shrink-0 items-center justify-center rounded-full bg-brand-light font-display font-bold text-brand"
      >
        {rank.rank}
      </span>
      <span className="min-w-0 flex-1">
        <span className="flex flex-wrap items-center gap-x-2 gap-y-1">
          <strong className="text-base break-keep text-ink">
            <span className="sr-only">{rank.rank}위 </span>
            {ingredient.standardName}
          </strong>
          {preference && (
            <span
              className={`rounded-sm px-1.5 py-0.5 text-xs font-medium ${
                preference === "AVOIDED" ? "bg-badge-avoid-bg text-badge-avoid" : "bg-brand-light text-brand-dark"
              }`}
            >
              내 {PREFERENCE_LABEL[preference]}
            </span>
          )}
        </span>
        {ingredient.description && (
          <span className="mt-1 line-clamp-1 text-sm text-ink">{ingredient.description}</span>
        )}
        <span className="mt-1 block text-xs text-muted">포함 제품 {formatCount(ingredient.productCount)}개</span>
      </span>
      <Icon name="chevronRight" size={17} className="shrink-0 text-subtle" />
    </Link>
  );
}
