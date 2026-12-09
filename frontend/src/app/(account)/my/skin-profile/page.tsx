import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { Suspense } from "react";

import { serverApi } from "@/lib/api/server";
import { loginOnUnauthorized } from "@/lib/auth/loginRedirect.server";
import { getSkinProfileOptions } from "@/lib/profile/getSkinProfileOptions";
import { EDIT_PATH, ONBOARDING_PATH } from "@/lib/profile/paths";
import { getMySkinProfile } from "@/lib/profile/server";
import type { IngredientPreferences } from "@/lib/search/types";

import { SkinProfileEditForm } from "./SkinProfileEditForm";

export const metadata: Metadata = { title: "피부 프로필 수정" };

/**
 * 피부 프로필 수정 (FR-PRF-04). 온보딩과 달리 한 화면에서 섹션별로 고친다.
 * 로그인해야 볼 수 있다 (/my/* 는 proxy가 비회원을 로그인 화면으로 보냄). 쿠키가 무효면(401) 여기서 로그인으로 보낸다.
 */
export default function SkinProfileEditPage() {
  return (
    <main className="flex flex-1 flex-col px-screen pt-2">
      <h1 className="text-2xl font-bold">피부 프로필 수정</h1>
      <Suspense fallback={<EditSkeleton />}>
        <EditContent />
      </Suspense>
    </main>
  );
}

async function EditContent() {
  // 로그인 쿠키로 프로필을 먼저 불러와 이 부분을 요청 시점에 그리게 한다. 빌드 때(백엔드 없음) 선택지를 미리 불러오지 않는다
  const profile = await getMySkinProfile().catch(loginOnUnauthorized(EDIT_PATH));
  const [options, preferences] = await Promise.all([
    getSkinProfileOptions(),
    // 성분 개수는 안내용이라 불러오지 못해도 화면은 그린다
    serverApi.get<IngredientPreferences>("/api/users/me/ingredient-preferences").catch(() => null),
  ]);
  // 아직 입력하지 않았으면 단계형 입력으로 (입력 후 이 화면으로 돌아온다)
  if (!profile) {
    redirect(`${ONBOARDING_PATH}?next=${encodeURIComponent(EDIT_PATH)}`);
  }
  const ingredientCounts = preferences
    ? { avoided: preferences.avoided.items.length, preferred: preferences.preferred.items.length }
    : null;
  return <SkinProfileEditForm options={options} profile={profile} ingredientCounts={ingredientCounts} />;
}

function EditSkeleton() {
  return (
    <div aria-busy="true" aria-label="피부 프로필을 불러오는 중" className="mt-6 flex flex-col gap-8">
      {[0, 1, 2].map((i) => (
        <div key={i} className="flex flex-col gap-3">
          <div className="h-5 w-24 rounded-md bg-surface-muted" />
          <div className="h-24 animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
        </div>
      ))}
    </div>
  );
}
