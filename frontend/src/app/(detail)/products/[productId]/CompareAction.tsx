"use client";

import Link from "next/link";
import type { ReactNode } from "react";

import { Button, buttonClassName } from "@/components/ui/Button";
import { Icon } from "@/components/ui/Icon";
import { compareButtonLabel } from "@/lib/compare/display";
import { comparePath } from "@/lib/compare/paths";
import type { CompareOwner } from "@/lib/compare/types";
import { useCompareList } from "@/lib/compare/useCompareList";
import { toast } from "@/lib/toast";

type CompareActionProps = { owner: CompareOwner; productId: number; categoryCode: string };

/**
 * 상품 상세 아래에 붙는 비교 담기 버튼 (FR-CMP-01, 시안 sticky-action).
 * 담기 전에는 "비교에 담기", 담은 뒤에는 빼기와 비교 화면(담은 순서대로)으로 가는 버튼을 보여준다.
 * 비회원도 담을 수 있다 (브라우저에 보관하고 로그인하면 계정으로 옮긴다).
 */
export function CompareAction({ owner, productId, categoryCode }: CompareActionProps) {
  const { ids, busy, add, remove } = useCompareList(owner);
  const inList = ids.includes(productId);

  async function removeThis() {
    if (await remove([productId])) toast.info("비교 목록에서 뺐어요.");
  }

  return (
    <CompareBar>
      {inList ? (
        <>
          <Button variant="secondary" className="shrink-0" onClick={removeThis}>
            빼기
          </Button>
          <Link href={comparePath(ids)} className={buttonClassName("primary", "flex-1")}>
            <Icon name="columns" size={19} />
            {compareButtonLabel(true, ids.length)}
          </Link>
        </>
      ) : (
        <Button className="flex-1" loading={busy} onClick={() => add({ productId, categoryCode })}>
          {!busy && <Icon name="plus" size={19} />}
          {compareButtonLabel(false, ids.length)}
        </Button>
      )}
    </CompareBar>
  );
}

/** 화면 아래에 고정되는 버튼 줄. 불러오는 동안에도 같은 자리를 잡아 둔다 */
export function CompareBar({ children }: { children?: ReactNode }) {
  return (
    <div
      data-action-bar
      className="fixed inset-x-0 bottom-0 z-10 mx-auto flex w-full max-w-app gap-2 bg-surface/95 px-screen pt-3 pb-[calc(env(safe-area-inset-bottom)+16px)] backdrop-blur">
      {children ?? <div className="h-12 flex-1 animate-pulse rounded-md bg-surface-muted motion-reduce:animate-none" />}
    </div>
  );
}
