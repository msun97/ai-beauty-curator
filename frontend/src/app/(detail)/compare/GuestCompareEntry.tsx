"use client";

import { useRouter } from "next/navigation";
import { useEffect, useSyncExternalStore } from "react";

import { readGuestCompare, serverGuestCompare, subscribeGuestCompare } from "@/lib/compare/guestCompare";
import { comparePath } from "@/lib/compare/paths";

import { CompareSkeleton } from "./CompareSkeleton";
import { EmptyCompare } from "./EmptyCompare";

const noop = () => () => {};

/**
 * 비회원이 주소에 제품 없이 들어왔을 때: 브라우저에 담아 둔 목록(담은 순서대로)으로 비교 화면을 연다.
 * 서버에서는 브라우저 목록을 알 수 없어, 화면이 뜬 뒤 읽기 전까지는 뼈대만 보여준다.
 */
export function GuestCompareEntry() {
  const router = useRouter();
  const hydrated = useSyncExternalStore(
    noop,
    () => true,
    () => false,
  );
  const items = useSyncExternalStore(subscribeGuestCompare, readGuestCompare, serverGuestCompare);
  const ids = items.map((i) => i.productId);
  const target = ids.length > 0 ? comparePath(ids) : null;

  useEffect(() => {
    if (hydrated && target) router.replace(target);
  }, [hydrated, target, router]);

  if (!hydrated || target) return <CompareSkeleton />;
  return <EmptyCompare />;
}
