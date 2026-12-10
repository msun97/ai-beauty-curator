import Link from "next/link";
import { redirect } from "next/navigation";
import type { ReactNode } from "react";

import { buttonClassName } from "@/components/ui/Button";
import { Icon } from "@/components/ui/Icon";
import { TraceId } from "@/components/ui/TraceId";
import { describeError } from "@/lib/api/errors";
import { loginPath } from "@/lib/auth/nextPath";
import { EDIT_PATH, ingredientsPath, ONBOARDING_PATH } from "@/lib/profile/paths";
import { computedAtText, emptyText, hasNotInterested, staleNotice } from "@/lib/recommend/display";
import { loadLatestRecommendation } from "@/lib/recommend/recommend.server";
import { recommendPath } from "@/lib/recommend/paths";
import type { Recommendation } from "@/lib/recommend/types";

import { ExclusionNotice } from "./ExclusionNotice";
import { NotInterestedSheet } from "./NotInterestedSheet";
import { RecommendList } from "./RecommendList";
import { RecommendNow } from "./RecommendNow";

/**
 * 카테고리 하나의 추천. 가장 최근 결과를 보여주고, 아직 추천받은 적이 없으면 바로 추천받는다.
 * 안내 상태(로그인·프로필·동의·실패)는 이 자리에서 보여준다 (카테고리 탭은 남는다).
 */
export async function RecommendBody({ category }: { category: string | null }) {
  const state = await loadLatestRecommendation(category);
  const here = recommendPath(category);

  switch (state.kind) {
    case "guest":
      redirect(loginPath(here));
    case "noProfile":
      redirect(`${ONBOARDING_PATH}?next=${encodeURIComponent(here)}`);
    case "noConsent":
      return (
        <Panel icon="info" title="피부 정보 이용 동의가 필요해요" description="동의하면 내 피부에 맞는 제품을 추천해 드려요.">
          <Link href={EDIT_PATH} className={buttonClassName("primary", "mt-5")}>
            동의하러 가기
          </Link>
        </Panel>
      );
    case "unavailable": {
      const { message, traceId } = describeError(state.error);
      return (
        <Panel icon="alert" title="추천을 불러오지 못했어요" description={message} alert>
          <TraceId value={traceId} className="mt-2" />
          <a href={here} className={buttonClassName("secondary", "mt-5")}>
            다시 시도
          </a>
        </Panel>
      );
    }
    case "none":
      return <RecommendNow category={category} mode="auto" />;
    case "ready": {
      const { recommendation } = state;
      const { exclusion, items } = recommendation;
      const empty = items.length === 0 ? emptyText(exclusion) : null;
      return (
        <>
          <RecommendStatus recommendation={recommendation} category={category} />
          <ExclusionNotice
            exclusion={exclusion}
            action={hasNotInterested(exclusion) && <NotInterestedSheet category={category} />}
          />
          {empty ? (
            <Panel icon="info" title={empty.title} description={empty.description}>
              {/* 다 빠진 경우: 빠지게 한 기피 성분을 바로 고칠 수 있게 한다 (관심 없어요는 위 안내의 버튼으로) */}
              {exclusion.total > 0 ? (
                <Link href={ingredientsPath("avoided")} className={buttonClassName("secondary", "mt-5")}>
                  기피 성분 확인하기
                </Link>
              ) : (
                <Link href="/search" className={buttonClassName("secondary", "mt-5")}>
                  제품 둘러보기
                </Link>
              )}
            </Panel>
          ) : (
            // 다시 추천받으면 피드백 상태를 새 결과로 다시 시작한다.
            // 카드 제목(h3) 위에 목록 제목을 둬서 제목 단계가 h1 → h3로 건너뛰지 않게 한다 (NFR-UX-03)
            <section aria-labelledby="recommend-list-title">
              <h2 id="recommend-list-title" className="sr-only">
                추천 제품
              </h2>
              <RecommendList key={recommendation.id} recommendationId={recommendation.id} items={items} />
            </section>
          )}
          <p className="mx-screen mt-6 flex items-start gap-1.5 rounded-md bg-surface-muted px-4 py-3 text-xs text-muted">
            <Icon name="info" size={14} className="mt-0.5 shrink-0" />
            {recommendation.disclaimer}
          </p>
        </>
      );
    }
  }
}

/**
 * 추천받은 시각과 다시 추천받기. 프로필(선호·기피 성분 포함)이나 추천 기준이 바뀌었으면
 * 그 사실을 알리고 큰 버튼으로 다시 추천받기를 권한다 (FR-PRF-04, FR-ADM-08).
 */
function RecommendStatus({ recommendation, category }: { recommendation: Recommendation; category: string | null }) {
  const stale = staleNotice(recommendation);
  const computedAt = computedAtText(recommendation.createdAt);
  if (stale) {
    return (
      <section role="status" className="mx-screen mt-4 rounded-md bg-brand-tint px-4 py-4">
        <h2 className="flex items-center gap-1.5 text-sm font-bold text-ink">
          <Icon name="info" size={16} className="shrink-0 text-brand" />
          {stale.title}
        </h2>
        <p className="mt-1 text-sm text-muted">
          {stale.description}
          {computedAt && <span className="block text-xs">{computedAt}</span>}
        </p>
        <div className="mt-3">
          <RecommendNow category={category} mode="primary" />
        </div>
      </section>
    );
  }
  return (
    <div className="mx-screen mt-3 flex items-center justify-between gap-2">
      <p className="text-xs text-muted">{computedAt}</p>
      <RecommendNow category={category} mode="compact" />
    </div>
  );
}

/** 추천 자리를 대신하는 안내 상자 */
function Panel({
  icon,
  title,
  description,
  alert = false,
  children,
}: {
  icon: "info" | "alert";
  title: string;
  description: string;
  alert?: boolean;
  children?: ReactNode;
}) {
  return (
    <div
      role={alert ? "alert" : undefined}
      className="mx-screen mt-6 flex flex-col items-center rounded-card bg-surface-muted px-5 py-8 text-center"
    >
      <Icon name={icon} size={28} className={alert ? "text-danger" : "text-brand"} />
      <h2 className="mt-3 text-base font-bold text-ink">{title}</h2>
      <p className="mt-1.5 text-sm text-muted">{description}</p>
      {children}
    </div>
  );
}
