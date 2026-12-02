import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { Suspense } from "react";

import { getSkinProfileOptions } from "@/lib/profile/getSkinProfileOptions";
import { EDIT_PATH, ONBOARDING_PATH } from "@/lib/profile/paths";
import { getMySkinProfile } from "@/lib/profile/server";

import { SkinProfileEditForm } from "./SkinProfileEditForm";

export const metadata: Metadata = { title: "피부 프로필 수정" };

/**
 * 피부 프로필 수정 (FR-PRF-04). 온보딩과 달리 한 화면에서 섹션별로 고친다.
 * 로그인해야 볼 수 있다 (/my/* 는 proxy가 비회원을 로그인 화면으로 보냄).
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
  const [options, profile] = await Promise.all([getSkinProfileOptions(), getMySkinProfile()]);
  // 아직 입력하지 않았으면 단계형 입력으로 (입력 후 이 화면으로 돌아온다)
  if (!profile) {
    redirect(`${ONBOARDING_PATH}?next=${encodeURIComponent(EDIT_PATH)}`);
  }
  return <SkinProfileEditForm options={options} profile={profile} />;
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
