import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { Suspense } from "react";

import { TabPlaceholder } from "@/components/layout/TabPlaceholder";
import { ONBOARDING_PATH } from "@/lib/profile/paths";
import { getMySkinProfile } from "@/lib/profile/server";

export const metadata: Metadata = { title: "추천" };

export default function RecommendPage() {
  return (
    <>
      <Suspense>
        <RequireSkinProfile />
      </Suspense>
      <TabPlaceholder title="추천" description="내 피부 프로필에 맞춘 제품을 추천해 드려요." />
    </>
  );
}

/** 피부 프로필이 없으면 온보딩으로 보낸다 (입력 후 다시 추천으로). 조회에 실패하면 화면은 그대로 둔다 */
async function RequireSkinProfile() {
  const profile = await getMySkinProfile().catch(() => undefined);
  if (profile === null) {
    redirect(`${ONBOARDING_PATH}?next=${encodeURIComponent("/recommend")}`);
  }
  return null;
}
