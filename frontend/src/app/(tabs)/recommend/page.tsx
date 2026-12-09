import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { Suspense } from "react";

import { getSkinProfileOptions } from "@/lib/profile/getSkinProfileOptions";
import { ONBOARDING_PATH } from "@/lib/profile/paths";
import { getMySkinProfile } from "@/lib/profile/server";
import { parseRecommendCategory } from "@/lib/recommend/display";
import { recommendPath } from "@/lib/recommend/paths";

import { CategoryTabs } from "./CategoryTabs";
import { RecommendBody } from "./RecommendBody";
import { RecommendSkeleton } from "./RecommendSkeleton";

/** 사람마다 다른 결과라 검색에 노출하지 않는다 */
export const metadata: Metadata = { title: "추천", robots: { index: false, follow: false } };

/**
 * 개인화 추천 (FR-REC-03·04·06·09). 로그인 필요 (proxy의 PROTECTED_PATHS).
 * 카테고리는 주소에 있다. 주소(searchParams)를 읽는 부분은 <Suspense> 안에 둬서 제목은 바로 보인다 (cacheComponents).
 */
export default function RecommendPage(props: PageProps<"/recommend">) {
  return (
    <main className="flex flex-1 flex-col pb-8">
      <header className="px-screen pt-8">
        <h1 className="text-2xl font-bold">추천</h1>
        <p className="mt-2 text-sm text-muted">내 피부 프로필에 맞춰 고른 제품이에요.</p>
      </header>
      <Suspense fallback={<RecommendSkeleton />}>
        <RecommendContent searchParams={props.searchParams} />
      </Suspense>
    </main>
  );
}

async function RecommendContent({ searchParams }: Pick<PageProps<"/recommend">, "searchParams">) {
  const [raw, options, profile] = await Promise.all([
    searchParams,
    // 카테고리 목록을 못 불러오면 탭 없이 전체 추천만 보여준다
    getSkinProfileOptions().catch(() => null),
    // 조회에 실패하면 추천 API가 다시 확인하므로 여기서는 넘어간다
    getMySkinProfile().catch(() => undefined),
  ]);
  const categories = options?.categories ?? [];
  const category = parseRecommendCategory(raw.category, categories);
  // 프로필이 없으면 입력하고 이 카테고리로 돌아온다
  if (profile === null) redirect(`${ONBOARDING_PATH}?next=${encodeURIComponent(recommendPath(category))}`);

  return (
    <>
      {categories.length > 0 && <CategoryTabs categories={categories} current={category} />}
      {/* 카테고리를 바꾸면 탭은 그대로 두고 추천만 불러오는 동안 자리 표시를 둔다 */}
      <Suspense key={category ?? ""} fallback={<RecommendSkeleton withTabs={false} />}>
        <RecommendBody category={category} />
      </Suspense>
    </>
  );
}
