"use client";

import { useState } from "react";

import { ShareCardSheet } from "@/components/share/ShareCardSheet";
import { Icon } from "@/components/ui/Icon";
import type { SkinProfile } from "@/lib/profile/types";
import { profileCardContent } from "@/lib/share/cardContent";

/**
 * 나의 피부 프로필 카드 (FR-SHR-04): 피부 타입과 고민을 담은 이미지 카드.
 * 카드의 목적이 피부 정보라 피부 타입·고민을 골라 둔 채 열고, 민감 여부는 사용자가 고르면 넣는다.
 */
export function ProfileShareCard({
  profile,
  nickname,
  siteHost,
}: {
  profile: SkinProfile;
  nickname: string | null;
  /** 카드에 찍을 서비스 주소 (배포 주소가 없으면 null) */
  siteHost: string | null;
}) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        className="mt-3 flex min-h-14 w-full items-center justify-between gap-3 rounded-card border border-line px-5 text-left text-base font-bold hover:bg-surface-muted focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
      >
        내 피부 프로필 카드 공유
        <Icon name="share" size={18} className="shrink-0 text-subtle" />
      </button>
      <ShareCardSheet
        open={open}
        onClose={() => setOpen(false)}
        title="나의 피부 프로필 카드"
        defaultItems={["skinType", "concerns"]}
        buildContent={(items) => profileCardContent(profile, items, nickname, siteHost)}
      />
    </>
  );
}
