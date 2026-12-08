"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";

import { CompatNotice } from "@/components/product/CompatNotice";
import { Icon } from "@/components/ui/Icon";
import { compareHeadline, compatGateOf, unavailableMessage } from "@/lib/compare/compareDisplay";
import { MIXED_CATEGORY_MESSAGE } from "@/lib/compare/display";
import { comparePath } from "@/lib/compare/paths";
import type { CompareOwner, Comparison } from "@/lib/compare/types";
import { useCompareList } from "@/lib/compare/useCompareList";
import { toast } from "@/lib/toast";

import { CompareTable } from "./CompareTable";
import { EmptyCompare } from "./EmptyCompare";

type CompareViewProps = { comparison: Comparison; owner: CompareOwner };

/**
 * 비교 화면 본문 (FR-CMP-02·03).
 * - 없거나 숨겨진 제품(unavailableProductIds)은 비교 목록에서 지우고 알린다
 * - 카테고리가 섞였으면 안내, 궁합을 볼 수 없으면 그 이유에 맞는 안내(로그인·프로필·동의)를 띄운다
 * - 열을 빼면 비교 목록에서도 빼고 주소(열 순서)를 고친다
 */
export function CompareView({ comparison, owner }: CompareViewProps) {
  const router = useRouter();
  const { remove } = useCompareList(owner);
  const [removing, setRemoving] = useState<number | null>(null);
  const cleaned = useRef(false);
  const columns = comparison.products;
  const ids = columns.map((c) => c.product.id);

  // 볼 수 없게 된 제품은 한 번만 목록에서 지운다
  useEffect(() => {
    const gone = comparison.unavailableProductIds;
    if (cleaned.current || gone.length === 0) return;
    cleaned.current = true;
    const shown = comparison.products.map((c) => c.product.id);
    void remove(gone).then((ok) => {
      if (!ok) return;
      toast.info(unavailableMessage(gone.length));
      router.replace(comparePath(shown), { scroll: false });
    });
  }, [comparison.unavailableProductIds, comparison.products, remove, router]);

  async function removeColumn(productId: number) {
    setRemoving(productId);
    const ok = await remove([productId]);
    setRemoving(null);
    if (!ok) return;
    router.replace(comparePath(ids.filter((id) => id !== productId)), { scroll: false });
  }

  if (columns.length === 0) return <EmptyCompare />;

  const gate = compatGateOf(comparison.compatStatus);
  return (
    <main className="flex w-full min-w-0 flex-1 flex-col px-screen pt-2">
      <h1 className="text-xl font-bold text-ink">제품 비교</h1>
      <p className="mt-1 flex items-center gap-1.5 text-sm text-muted">
        <Icon name="info" size={16} className="shrink-0" />
        {compareHeadline(columns.length)}
      </p>
      {comparison.mixedCategory && (
        <p role="note" className="mt-3 rounded-md bg-badge-check-bg px-4 py-3 text-sm break-keep text-badge-check">
          {MIXED_CATEGORY_MESSAGE}
        </p>
      )}
      {gate && <CompatNotice gate={gate} returnTo={comparePath(ids)} className="mt-3" />}

      {/* min-w-0: 세로 flex 안에서 넓은 표가 화면 폭을 밀어내지 않고 이 칸 안에서 가로로 밀리게 한다 */}
      <div className="mt-4 min-w-0">
        <CompareTable
          columns={columns}
          compatStatus={comparison.compatStatus}
          onRemove={removeColumn}
          removing={removing}
        />
      </div>
      {columns.length >= 2 && (
        <p className="mt-3 text-center text-xs text-muted sm:hidden">옆으로 밀어 제품을 비교해 보세요</p>
      )}
      <p className="mt-6 text-xs text-muted">
        리뷰 경향은 주제를 말한 리뷰 중 긍정 리뷰의 비율이에요. 10건이 안 되면 참고용으로 봐 주세요. 궁합과 성분 정보는
        참고용이며 효능이나 안전성을 보장하지 않아요.
      </p>
    </main>
  );
}
