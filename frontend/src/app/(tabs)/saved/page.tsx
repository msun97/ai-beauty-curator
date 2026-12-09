import type { Metadata } from "next";
import { Suspense } from "react";

import { loginOnUnauthorized } from "@/lib/auth/loginRedirect.server";
import { loadFirstBookmarkPage } from "@/lib/bookmark/bookmark.server";
import { SAVED_PATH } from "@/lib/bookmark/paths";
import { loadBadgeState } from "@/lib/compat/badges.server";
import { loadCompareOwner } from "@/lib/compare/compareList.server";

import { BookmarkList } from "./BookmarkList";
import { CompareShortcut } from "./CompareShortcut";

export const metadata: Metadata = { title: "저장" };

/**
 * 저장 탭 (FR-SHR-01). 로그인해야 볼 수 있다 (proxy가 비회원을 로그인 화면으로 보냄).
 * 비교 중인 제품으로 가는 줄 → 북마크 목록(최근 저장순) 순서로 보여준다.
 * 목록은 요청마다 쿠키로 조회하므로 <Suspense> 안에서 불러온다 (cacheComponents).
 */
export default function SavedPage() {
  return (
    <main className="flex flex-1 flex-col px-screen pt-8 pb-8">
      <h1 className="text-2xl font-bold">저장</h1>
      <Suspense fallback={<SavedSkeleton />}>
        <SavedContent />
      </Suspense>
    </main>
  );
}

async function SavedContent() {
  const [first, owner] = await Promise.all([
    // 쿠키가 무효면 로그인으로, 그 밖의 실패는 (tabs)/error.tsx가 다시 시도 화면을 보여준다
    loadFirstBookmarkPage().catch(loginOnUnauthorized(SAVED_PATH)),
    loadCompareOwner(),
  ]);
  const badgeState = await loadBadgeState(first.items.map((i) => i.product.id));
  return (
    <>
      <CompareShortcut owner={owner} />
      <BookmarkList initial={first} badgeState={badgeState} />
    </>
  );
}

function SavedSkeleton() {
  return (
    <div aria-busy="true" aria-label="저장한 제품을 불러오는 중" className="mt-6 flex flex-col gap-3">
      {[0, 1, 2].map((i) => (
        <div key={i} className="h-28 animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
      ))}
    </div>
  );
}
