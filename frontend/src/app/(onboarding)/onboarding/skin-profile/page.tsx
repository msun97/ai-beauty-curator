import type { Metadata } from "next";
import { Suspense } from "react";

import { getCurrentUser } from "@/lib/api/server";
import { safeNextPath } from "@/lib/auth/nextPath";
import { getSkinProfileOptions } from "@/lib/profile/getSkinProfileOptions";

import { OnboardingFlow } from "./OnboardingFlow";

/** 저장 후 기본으로 갈 화면 */
const DEFAULT_AFTER_ONBOARDING = "/recommend";

export const metadata: Metadata = { title: "피부 프로필" };

/**
 * 피부 프로필 온보딩 (단계형, FR-PRF-01). 비회원도 입력할 수 있다 (FR-PRF-05).
 * 선택지와 로그인 여부는 서버에서 불러오고, 단계 진행과 입력은 브라우저에서 한다.
 * ?next=: 저장 후 돌아갈 화면 (없으면 추천)
 */
export default function SkinProfileOnboardingPage(props: PageProps<"/onboarding/skin-profile">) {
  return (
    <Suspense fallback={<OnboardingSkeleton />}>
      <OnboardingContent searchParams={props.searchParams} />
    </Suspense>
  );
}

async function OnboardingContent({ searchParams }: Pick<PageProps<"/onboarding/skin-profile">, "searchParams">) {
  // 주소 값을 먼저 기다려 이 부분을 요청 시점에 그리게 한다. 빌드 때(백엔드 없음) 선택지를 미리 불러오지 않는다
  const params = await searchParams;
  const [options, user] = await Promise.all([getSkinProfileOptions(), getCurrentUser()]);
  const next = typeof params.next === "string" ? params.next : null;
  return <OnboardingFlow options={options} loggedIn={user !== null} nextPath={next ? safeNextPath(next) : DEFAULT_AFTER_ONBOARDING} />;
}

function OnboardingSkeleton() {
  return (
    <div aria-busy="true" aria-label="피부 프로필 입력 화면을 불러오는 중" className="flex flex-1 flex-col px-screen pt-4">
      <div className="h-14" />
      <div className="h-1.5 rounded-full bg-surface-muted" />
      <div className="mt-10 h-16 w-2/3 animate-pulse rounded-md bg-surface-muted motion-reduce:animate-none" />
      <div className="mt-8 grid grid-cols-2 gap-3">
        {[0, 1, 2, 3].map((i) => (
          <div key={i} className="h-24 animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
        ))}
      </div>
    </div>
  );
}
