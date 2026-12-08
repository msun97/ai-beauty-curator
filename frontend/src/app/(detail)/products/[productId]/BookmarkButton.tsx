"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";

import { Icon } from "@/components/ui/Icon";
import { loginPath } from "@/lib/auth/nextPath";
import { bookmarkApi } from "@/lib/bookmark/bookmarkApi";
import {
  BOOKMARK_ADDED_MESSAGE,
  BOOKMARK_LOGIN_MESSAGE,
  BOOKMARK_REMOVED_MESSAGE,
  bookmarkButtonLabel,
} from "@/lib/bookmark/display";
import type { BookmarkState } from "@/lib/bookmark/types";
import { toast } from "@/lib/toast";

const BUTTON =
  "flex size-11 shrink-0 items-center justify-center rounded-full hover:bg-surface-muted focus-visible:outline-2 focus-visible:outline-brand";

/**
 * 상품 상세의 북마크 버튼 (FR-SHR-01, 시안처럼 공유 버튼 옆).
 * - 누르면 바로 모양을 바꾸고 저장한다. 실패하면 되돌리고 알린다
 * - 비회원은 로그인 화면으로 보내고, 로그인하면 이 상품으로 돌아온다
 * - 상태를 불러오지 못했으면 버튼을 숨긴다 (잘못된 상태로 누르지 않게)
 */
export function BookmarkButton({ state, productId }: { state: BookmarkState; productId: number }) {
  const router = useRouter();
  const [bookmarked, setBookmarked] = useState(state.kind === "member" && state.bookmarked);
  const [saving, setSaving] = useState(false);

  if (state.kind === "unavailable") return null;

  async function toggle() {
    if (state.kind === "guest") {
      toast.info(BOOKMARK_LOGIN_MESSAGE);
      router.push(loginPath(`/products/${productId}`));
      return;
    }
    if (saving) return;
    const next = !bookmarked;
    setBookmarked(next);
    setSaving(true);
    try {
      if (next) await bookmarkApi.add(productId);
      else await bookmarkApi.remove(productId);
      toast.success(next ? BOOKMARK_ADDED_MESSAGE : BOOKMARK_REMOVED_MESSAGE);
    } catch (e) {
      setBookmarked(!next);
      toast.error(e);
    } finally {
      setSaving(false);
    }
  }

  return (
    <button
      type="button"
      onClick={toggle}
      aria-pressed={state.kind === "member" ? bookmarked : undefined}
      aria-label={bookmarkButtonLabel(bookmarked)}
      aria-busy={saving || undefined}
      className={`${BUTTON} ${bookmarked ? "text-brand" : "text-ink"}`}
    >
      <Icon name="bookmark" size={20} className={bookmarked ? "fill-current" : undefined} />
    </button>
  );
}

/** 상태를 불러오는 동안 같은 자리를 잡아 둔다 */
export function BookmarkButtonPlaceholder() {
  return (
    <span aria-hidden="true" className={`${BUTTON} text-subtle`}>
      <Icon name="bookmark" size={20} />
    </span>
  );
}
