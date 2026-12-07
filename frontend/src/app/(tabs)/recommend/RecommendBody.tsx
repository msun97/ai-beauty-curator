import Link from "next/link";
import { redirect } from "next/navigation";
import type { ReactNode } from "react";

import { buttonClassName } from "@/components/ui/Button";
import { Icon } from "@/components/ui/Icon";
import { TraceId } from "@/components/ui/TraceId";
import { describeError } from "@/lib/api/errors";
import { loginPath } from "@/lib/auth/nextPath";
import { EDIT_PATH, ONBOARDING_PATH } from "@/lib/profile/paths";
import { emptyText } from "@/lib/recommend/display";
import { loadLatestRecommendation } from "@/lib/recommend/recommend.server";
import { recommendPath } from "@/lib/recommend/paths";

import { ExclusionNotice } from "./ExclusionNotice";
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
      return <RecommendNow category={category} auto />;
    case "ready": {
      const { exclusion, items } = state.recommendation;
      if (items.length === 0) {
        const empty = emptyText(exclusion);
        return (
          <>
            <ExclusionNotice exclusion={exclusion} />
            <Panel icon="info" title={empty.title} description={empty.description} />
          </>
        );
      }
      return (
        <>
          <ExclusionNotice exclusion={exclusion} />
          <RecommendList items={items} />
        </>
      );
    }
  }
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
