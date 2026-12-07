"use client";

import Link from "next/link";
import { useState } from "react";

import { CompatBadge } from "@/components/product/CompatBadge";
import { ProductCard } from "@/components/product/ProductCard";
import { loginPath } from "@/lib/auth/nextPath";
import type { BadgeState } from "@/lib/compat/badgeState";
import { fetchCompatBadges } from "@/lib/compat/compatApi";
import type { CompatBadge as CompatBadgeData } from "@/lib/compat/types";
import { EDIT_PATH, ONBOARDING_PATH } from "@/lib/profile/paths";
import { formatRank, growthReasons, shortProof } from "@/lib/trend/display";
import { TREND_TOP_COUNT } from "@/lib/trend/paths";
import { trendApi } from "@/lib/trend/trendApi";
import type { TrendPage, TrendProduct } from "@/lib/trend/types";

import { LoadMoreFooter } from "./LoadMoreFooter";
import { RankMoveMark } from "./RankMoveMark";
import { useTrendPages } from "./useTrendPages";

type ProductTrendProps = {
  initial: TrendPage<TrendProduct>;
  badgeState: BadgeState;
};

/**
 * 제품 탭 (FR-TRD-01·02).
 * - 이번 주 급상승 TOP 10: 가로 스크롤 랭킹 카드 (순위, 근거 한 줄, 순위 변동)
 * - 트렌드 제품 피드: 카드마다 궁합 배지와 이유 한 줄(로그인 + 프로필이 있을 때), 순위 근거. 끝에 닿으면 이어 불러온다
 */
export function ProductTrend({ initial, badgeState }: ProductTrendProps) {
  const [badges, setBadges] = useState<Record<number, CompatBadgeData>>(
    badgeState.kind === "ready" ? badgeState.badges : {},
  );
  const badgesReady = badgeState.kind === "ready";
  const { items, hasNext, loadingMore, loadError, loadMore, sentinel } = useTrendPages(
    initial,
    (page, snapshotId) => trendApi.products(page, snapshotId),
    (item) => item.product.id,
    (added) => {
      if (!badgesReady) return;
      // 배지를 못 불러와도 목록은 그대로 보여준다 (배지만 빠짐)
      fetchCompatBadges(added.map((item) => item.product.id)).then(
        (more) => setBadges((prev) => ({ ...prev, ...more })),
        () => undefined,
      );
    },
  );
  const top = initial.items.slice(0, TREND_TOP_COUNT);

  return (
    <>
      <section aria-labelledby="trend-top-heading" className="mt-6">
        <div className="flex items-end justify-between px-screen">
          <div>
            <p className="font-display text-2xs font-bold tracking-widest text-brand">WEEKLY HOT</p>
            <h2 id="trend-top-heading" className="mt-1 text-lg font-bold">
              이번 주 급상승 TOP {top.length}
            </h2>
          </div>
        </div>
        <ol className="relative mt-3 flex snap-x gap-3 overflow-x-auto px-screen pb-2 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
          {top.map((item) => (
            <li key={item.product.id} className="w-36 shrink-0 snap-start">
              <RankCard item={item} />
            </li>
          ))}
        </ol>
      </section>

      <section aria-labelledby="trend-feed-heading" className="mt-8 px-screen">
        <p className="font-display text-2xs font-bold tracking-widest text-brand">FOR YOUR SKIN</p>
        <h2 id="trend-feed-heading" className="mt-1 text-lg font-bold">
          지금 뜨는 제품, 내 피부와는?
        </h2>
        <BadgeNotice state={badgeState} />
        <ul className="mt-3 flex flex-col gap-3">
          {items.map((item) => (
            <li key={item.product.id}>
              <FeedCard item={item} badge={badges[item.product.id]} />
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

function RankCard({ item }: { item: TrendProduct }) {
  const { product, rank } = item;
  const proof = shortProof(rank);
  return (
    <Link
      href={`/products/${product.id}`}
      className="flex h-full flex-col overflow-hidden rounded-card border border-line bg-surface shadow-soft focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
    >
      <div className="relative flex aspect-square items-center justify-center bg-brand-tint">
        {product.imageUrl ? (
          // 외부 판매처 이미지라 도메인을 미리 알 수 없어 next/image 대신 img를 쓴다
          // eslint-disable-next-line @next/next/no-img-element
          <img src={product.imageUrl} alt="" className="absolute inset-0 size-full object-cover" loading="lazy" />
        ) : (
          <span aria-hidden="true" className="font-display text-3xl font-bold text-brand/70">
            {Array.from(product.brandName)[0]}
          </span>
        )}
        <span className="absolute top-2 left-2 font-display text-xl font-extrabold text-ink-strong">
          <span className="sr-only">{rank.rank}위</span>
          <span aria-hidden="true">{formatRank(rank.rank)}</span>
        </span>
        {proof && (
          <span className="absolute right-2 bottom-2 rounded-sm bg-surface/90 px-1.5 py-0.5 text-2xs font-bold text-brand-dark">
            {proof}
          </span>
        )}
      </div>
      <div className="flex flex-1 flex-col gap-0.5 px-3 py-2.5">
        <span className="truncate text-2xs text-muted">{product.brandName}</span>
        <h3 className="line-clamp-2 text-sm font-bold break-keep text-ink">{product.name}</h3>
        <RankMoveMark rank={rank} className="mt-auto pt-1" />
      </div>
    </Link>
  );
}

function FeedCard({ item, badge }: { item: TrendProduct; badge: CompatBadgeData | undefined }) {
  const reasons = growthReasons(item.rank);
  return (
    <ProductCard
      product={item.product}
      badge={badge && <CompatBadge code={badge.badge.code} label={badge.badge.label} />}
      note={
        <>
          {badge && <p className="line-clamp-1 text-xs text-ink">{badge.reason}</p>}
          <p className="flex items-center gap-1.5 text-xs text-muted">
            <span className="font-bold text-brand-dark">{item.rank.rank}위</span>
            <RankMoveMark rank={item.rank} />
            {reasons.length > 0 && <span className="truncate">· {reasons.join(" · ")}</span>}
          </p>
        </>
      }
    />
  );
}

/** 배지를 붙일 수 없을 때의 안내 (비회원 → 로그인, 프로필 없음 → 입력, 동의 철회 → 동의) */
function BadgeNotice({ state }: { state: BadgeState }) {
  const notice =
    state.kind === "guest"
      ? { text: "로그인하면 내 피부와의 궁합을 함께 알려드려요.", href: loginPath("/"), action: "로그인하기" }
      : state.kind === "noProfile"
        ? { text: "피부 프로필을 입력하면 궁합 배지를 보여드려요.", href: ONBOARDING_PATH, action: "프로필 입력" }
        : state.kind === "noConsent"
          ? { text: "피부 정보 이용에 동의하면 궁합 배지를 보여드려요.", href: EDIT_PATH, action: "동의하러 가기" }
          : null;
  if (!notice) return null;
  return (
    <p className="mt-3 flex flex-wrap items-center gap-x-2 rounded-md bg-brand-tint px-4 py-3 text-sm text-ink">
      {notice.text}
      <Link href={notice.href} className="font-bold text-brand underline underline-offset-2">
        {notice.action}
      </Link>
    </p>
  );
}
