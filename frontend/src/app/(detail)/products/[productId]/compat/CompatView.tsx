import Link from "next/link";

import { CompatBadge } from "@/components/product/CompatBadge";
import { Icon } from "@/components/ui/Icon";
import {
  avoidedRawName,
  compatHeadline,
  FACTOR_META,
  factorLevel,
  factorShares,
  scoreText,
} from "@/lib/compat/display";
import type { CompatAvoidedIngredient, CompatFactor, CompatResult } from "@/lib/compat/types";
import type { ProductDetail } from "@/lib/product/types";
import type { SkinProfile } from "@/lib/profile/types";
import { EDIT_PATH, ingredientsPath } from "@/lib/profile/paths";
import { publicSiteHost } from "@/lib/site";

import { CompatShareCard } from "./CompatShareCard";

type CompatViewProps = {
  product: ProductDetail;
  result: CompatResult;
  nickname: string | null;
};

type CompatPageViewProps = CompatViewProps & {
  /** 공유 카드에 넣을 피부 정보. 불러오지 못했으면 null */
  profile: SkinProfile | null;
};

/**
 * 궁합 상세 본문 (FR-REC-01·02·09).
 * 결과(배지·제목·적합도·이유)와 결과 카드 공유(FR-SHR-03) → 들어 있는 기피 성분 → 항목별 근거 → 함께 볼 안내 → 고지 문구 순서로 보여준다.
 */
export function CompatView({ product, result, nickname, profile }: CompatPageViewProps) {
  const scored = result.badge.code === "GOOD" || result.badge.code === "CHECK";
  return (
    <main className="flex w-full min-w-0 flex-1 flex-col px-screen pt-4">
      <CompatHero product={product} result={result} nickname={nickname} />
      <CompatShareCard product={product} result={result} profile={profile} siteHost={publicSiteHost()} />
      {result.avoided.length > 0 && <AvoidedSection avoided={result.avoided} />}
      {result.factors.length > 0 && (
        <FactorSection factors={result.factors} title={scored ? "이렇게 판단했어요" : "참고한 정보"} />
      )}
      {result.notices.length > 0 && <NoticeSection notices={result.notices} />}

      <p className="mt-6 text-sm text-muted">
        피부 상태가 바뀌었나요?{" "}
        <Link href={EDIT_PATH} className="font-bold text-brand underline underline-offset-2">
          피부 프로필 수정
        </Link>
        하면 궁합을 다시 계산해요.
      </p>
      <p className="mt-6 flex items-start gap-1.5 rounded-md bg-surface-muted px-4 py-3 text-xs text-muted">
        <Icon name="info" size={14} className="mt-0.5 shrink-0" />
        {result.disclaimer}
      </p>
    </main>
  );
}

/** 상품 이름, 큰 배지, 제목, 적합도, 이유 한 줄 */
function CompatHero({ product, result, nickname }: CompatViewProps) {
  const score = scoreText(result.badge.code, result.score);
  return (
    <section aria-labelledby="compat-title" className="flex flex-col items-center rounded-card bg-brand-tint px-5 py-7 text-center">
      <Link
        href={`/products/${product.id}`}
        className="text-sm break-keep text-muted underline-offset-2 hover:text-ink hover:underline"
      >
        {product.brand.name} {product.name}
      </Link>
      <div className="mt-3">
        <CompatBadge code={result.badge.code} label={result.badge.label} large />
      </div>
      <h1 id="compat-title" className="mt-3 text-2xl font-bold break-keep text-ink">
        {compatHeadline(result.badge.code, nickname)}
      </h1>
      {score && <p className="mt-1 font-display text-lg font-bold text-brand">{score}</p>}
      <p className="mt-2 text-sm break-keep text-ink">{result.reason}</p>
    </section>
  );
}

/** 들어 있는 기피 성분과 상품에 적힌 이름 (FR-REC-02). 점수와 관계없이 맨 위에 둔다 */
function AvoidedSection({ avoided }: { avoided: CompatAvoidedIngredient[] }) {
  return (
    <section aria-labelledby="compat-avoided" className="mt-6 rounded-card border border-badge-avoid bg-badge-avoid-bg px-5 py-4">
      <h2 id="compat-avoided" className="flex items-center gap-1.5 text-base font-bold text-badge-avoid">
        <Icon name="alert" size={18} />
        들어 있는 기피 성분 {avoided.length}개
      </h2>
      <ul className="mt-2 flex flex-col gap-1.5">
        {avoided.map((item) => {
          const raw = avoidedRawName(item);
          return (
            <li key={item.ingredientId} className="text-sm text-ink">
              <Link
                href={`/ingredients/${item.ingredientId}`}
                className="font-bold underline underline-offset-2 hover:text-badge-avoid"
              >
                {item.standardName}
              </Link>
              {raw && <span className="text-muted"> · 상품에는 ‘{raw}’(으)로 적혀 있어요</span>}
            </li>
          );
        })}
      </ul>
      <Link
        href={ingredientsPath("avoided")}
        className="mt-3 inline-flex min-h-11 items-center text-sm font-bold text-badge-avoid underline underline-offset-2"
      >
        기피 성분 관리
      </Link>
    </section>
  );
}

/** 항목별 근거 (피부 고민·피부 타입·선호 성분·가격·리뷰 경향, 받은 순서대로) */
function FactorSection({ factors, title }: { factors: CompatFactor[]; title: string }) {
  const shares = factorShares(factors);
  return (
    <section aria-labelledby="compat-factors" className="mt-8">
      <h2 id="compat-factors" className="text-lg font-bold">
        {title}
      </h2>
      <ul className="mt-3 flex flex-col divide-y divide-line rounded-card border border-line">
        {factors.map((factor) => (
          <FactorItem key={factor.factor} factor={factor} share={shares[factor.factor]} />
        ))}
      </ul>
    </section>
  );
}

const LEVEL_TONE = {
  good: "bg-badge-good-bg text-badge-good",
  mid: "bg-badge-check-bg text-badge-check",
  low: "bg-surface-muted text-muted",
  // 반영하지 않은 항목도 이유를 읽어야 하므로 흐리게 하지 않고 회색 꼬리표·아이콘으로만 구분한다 (대비 4.5:1)
  off: "border border-dashed border-line-strong bg-surface text-muted",
} as const;

function FactorItem({ factor, share }: { factor: CompatFactor; share: number | undefined }) {
  const meta = FACTOR_META[factor.factor];
  const level = factorLevel(factor);
  return (
    <li className="flex gap-3 px-4 py-4">
      <span
        className={`flex size-10 shrink-0 items-center justify-center rounded-full ${
          level === "off" ? "bg-surface-muted text-muted" : "bg-brand-light text-brand"
        }`}
      >
        <Icon name={meta?.icon ?? "info"} size={20} />
      </span>
      <div className="min-w-0 flex-1">
        <div className="flex items-center justify-between gap-2">
          <strong className="text-base text-ink">
            {meta?.label ?? factor.factor}
            {share !== undefined && (
              <>
                {" "}
                <span className="ml-1 text-xs font-normal text-muted">비중 {share}%</span>
              </>
            )}
          </strong>
          <span className={`shrink-0 rounded-sm px-2 py-0.5 text-2xs font-bold ${LEVEL_TONE[level]}`}>
            {level === "off" ? "반영 안 함" : `${Math.round(factor.score)}점`}
          </span>
        </div>
        <p className="mt-0.5 text-sm break-keep text-muted">{factor.message}</p>
      </div>
    </li>
  );
}

/** 함께 볼 안내 (예: 민감한 편인데 기피 성분이 없을 때) */
function NoticeSection({ notices }: { notices: string[] }) {
  return (
    <ul aria-label="함께 볼 안내" className="mt-4 flex flex-col gap-1.5">
      {notices.map((notice) => (
        <li key={notice} className="flex items-start gap-1.5 text-sm text-ink">
          <Icon name="info" size={16} className="mt-0.5 shrink-0 text-brand" />
          {notice}
        </li>
      ))}
    </ul>
  );
}
