import type { Metadata } from "next";
import { redirect } from "next/navigation";
import Link from "next/link";
import { Suspense } from "react";

import { buttonClassName } from "@/components/ui/Button";
import { ErrorState } from "@/components/ui/ErrorState";
import { loadComparison } from "@/lib/compare/compare.server";
import { loadCompareOwner } from "@/lib/compare/compareList.server";
import { comparePath, parseCompareIds } from "@/lib/compare/paths";
import { COMPARE_MAX_ITEMS } from "@/lib/compare/types";

import { CompareSkeleton } from "./CompareSkeleton";
import { CompareView } from "./CompareView";
import { EmptyCompare } from "./EmptyCompare";
import { GuestCompareEntry } from "./GuestCompareEntry";

/** 사람마다 다른 결과(궁합·기피 성분)가 섞여 검색에 노출하지 않는다 */
export const metadata: Metadata = { title: "제품 비교", robots: { index: false, follow: false } };

/**
 * 제품 비교 (FR-CMP-02·03). 비회원도 볼 수 있다.
 * 열 순서는 주소(?ids=3,1,2)에 있다. 주소에 제품이 없으면 담은 목록으로 연다:
 * 회원은 계정 목록으로 서버에서 바로 옮기고, 비회원은 브라우저 목록을 읽어 옮긴다.
 * 주소(searchParams)를 읽는 부분은 <Suspense> 안에 둔다 (cacheComponents).
 */
export default function ComparePage(props: PageProps<"/compare">) {
  return (
    <Suspense fallback={<CompareSkeleton />}>
      <CompareContent searchParams={props.searchParams} />
    </Suspense>
  );
}

async function CompareContent({ searchParams }: Pick<PageProps<"/compare">, "searchParams">) {
  const ids = parseCompareIds((await searchParams).ids, COMPARE_MAX_ITEMS);
  if (ids.length === 0) {
    const owner = await loadCompareOwner();
    if (owner.kind === "guest") return <GuestCompareEntry />;
    if (owner.kind === "unavailable") {
      return (
        <ErrorState
          title="비교 목록을 불러오지 못했어요"
          description={"잠시 후 다시 시도해 주세요."}
          actions={
            <>
              <a href={comparePath()} className={buttonClassName("primary")}>
                다시 시도
              </a>
              <Link href="/" className={buttonClassName("secondary")}>
                홈으로
              </Link>
            </>
          }
        />
      );
    }
    if (owner.list.items.length === 0) return <EmptyCompare />;
    redirect(comparePath(owner.list.items.map((i) => i.product.id)));
  }
  // 그 밖의 실패는 (detail)/error.tsx가 다시 시도 화면을 보여준다 (헤더는 남는다)
  const [comparison, owner] = await Promise.all([loadComparison(ids), loadCompareOwner()]);
  return <CompareView comparison={comparison} owner={owner} />;
}
