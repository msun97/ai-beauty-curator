import type { Metadata } from "next";
import { Suspense } from "react";

import { serverApi } from "@/lib/api/server";
import { loginOnUnauthorized } from "@/lib/auth/loginRedirect.server";
import { ingredientsPath, parseIngredientTab } from "@/lib/profile/paths";
import type { IngredientPreferences } from "@/lib/search/types";

import { IngredientPreferenceManager } from "./IngredientPreferenceManager";

export const metadata: Metadata = { title: "선호·기피 성분 관리" };

/**
 * 선호·기피 성분 관리 (FR-PRF-02, 03). 추가·삭제는 누를 때마다 바로 저장한다.
 * 로그인해야 볼 수 있다 (/my/* 는 proxy가 비회원을 로그인 화면으로 보냄). 쿠키가 무효면(401) 여기서 로그인으로 보낸다.
 */
export default function IngredientPreferencesPage(props: PageProps<"/my/ingredients">) {
  return (
    <main className="flex flex-1 flex-col px-screen pt-2 pb-8">
      <h1 className="text-2xl font-bold">선호·기피 성분 관리</h1>
      <Suspense fallback={<ManagerSkeleton />}>
        <ManagerContent searchParams={props.searchParams} />
      </Suspense>
    </main>
  );
}

async function ManagerContent({ searchParams }: Pick<PageProps<"/my/ingredients">, "searchParams">) {
  const tab = parseIngredientTab((await searchParams).tab);
  const preferences = await serverApi
    .get<IngredientPreferences>("/api/users/me/ingredient-preferences")
    .catch(loginOnUnauthorized(ingredientsPath(tab)));
  return <IngredientPreferenceManager initial={preferences} tab={tab} />;
}

function ManagerSkeleton() {
  return (
    <div aria-busy="true" aria-label="성분 목록을 불러오는 중" className="mt-6 flex flex-col gap-4">
      <div className="h-11 border-b border-line" />
      <div className="h-12 animate-pulse rounded-md bg-surface-muted motion-reduce:animate-none" />
      <div className="h-24 animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
    </div>
  );
}
