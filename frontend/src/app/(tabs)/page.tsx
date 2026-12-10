import type { Metadata } from "next";
import { Suspense } from "react";

import { Logo } from "@/components/Logo";
import { OPEN_GRAPH_BASE } from "@/lib/site";
import { parseTrendTab } from "@/lib/trend/paths";
import type { TrendTab } from "@/lib/trend/types";

import { TrendBody } from "./_trend/TrendBody";
import { TrendTabs } from "./_trend/TrendTabs";

const INTRO: Record<TrendTab, { eyebrow: string; title: string; accent: string }> = {
  products: { eyebrow: "BEAUTY TREND, FOR YOU", title: "지금 뜨는 뷰티,", accent: "내 피부와도 맞을까요?" },
  ingredients: { eyebrow: "INGREDIENT TREND, FOR YOU", title: "요즘 많이 찾는 성분,", accent: "내 피부와도 연결해 봐요" },
};

/** 홈 링크 공유 미리보기 (FR-SHR-02): og:url이 없으면 페이스북 공유 디버거가 경고한다. 탭(?tab=)은 같은 페이지로 본다 */
export const metadata: Metadata = {
  alternates: { canonical: "/" },
  openGraph: { ...OPEN_GRAPH_BASE, url: "/" },
};

/**
 * 홈 = 트렌드 피드 (FR-TRD-01). 제품·성분 탭은 주소(?tab=ingredients)에 둬서 뒤로 가기·공유해도 같은 탭이 보인다.
 * 주소(searchParams)를 읽는 부분은 <Suspense> 안에 둬서, 로고 영역은 링크마다 공유되고 바로 보인다 (cacheComponents).
 */
export default function Home(props: PageProps<"/">) {
  return (
    <main className="flex flex-1 flex-col pb-8">
      <header className="px-screen pt-5">
        <Logo className="text-2xl" />
      </header>
      <Suspense fallback={<TrendSkeleton />}>
        <TrendContent searchParams={props.searchParams} />
      </Suspense>
    </main>
  );
}

async function TrendContent({ searchParams }: Pick<PageProps<"/">, "searchParams">) {
  const tab = parseTrendTab((await searchParams).tab);
  const intro = INTRO[tab];
  return (
    <>
      <section className="px-screen pt-6">
        <p className="font-display text-2xs font-bold tracking-widest text-brand">{intro.eyebrow}</p>
        <h1 className="mt-2 text-2xl font-bold">
          {intro.title}
          <br />
          <span className="text-brand">{intro.accent}</span>
        </h1>
      </section>
      <TrendTabs current={tab} />
      {/* 탭을 바꾸면 탭 바는 그대로 두고 내용만 불러오는 동안 자리 표시를 둔다 */}
      <Suspense key={tab} fallback={<BodySkeleton />}>
        <TrendBody tab={tab} />
      </Suspense>
    </>
  );
}

function TrendSkeleton() {
  return (
    <div aria-busy="true" aria-label="트렌드를 불러오는 중" className="px-screen pt-6">
      <div className="h-3 w-40 rounded-sm bg-surface-muted" />
      <div className="mt-3 h-16 w-60 rounded-sm bg-surface-muted" />
      <div className="mt-6 h-11 rounded-md bg-surface-muted" />
    </div>
  );
}

function BodySkeleton() {
  return (
    <div aria-busy="true" aria-label="트렌드를 불러오는 중" className="mt-5 flex flex-col gap-3 px-screen">
      <div className="h-4 w-48 rounded-sm bg-surface-muted" />
      {[0, 1, 2].map((i) => (
        <div key={i} className="h-28 animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
      ))}
    </div>
  );
}
