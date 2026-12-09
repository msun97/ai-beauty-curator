"use client";

import { useState } from "react";

import { BottomSheet } from "@/components/ui/BottomSheet";
import { Button } from "@/components/ui/Button";
import { criteriaItems, weekLabel } from "@/lib/trend/display";
import type { TrendBasis, TrendCriteria } from "@/lib/trend/types";

type CriteriaSheetProps = {
  criteria: TrendCriteria;
  basis: TrendBasis;
};

/** "순위 산정 기준 보기" 링크와 바텀시트 (FR-TRD-04). 지금 보이는 순위를 만든 기준(가중치·기준값)을 보여준다 */
export function CriteriaSheet({ criteria, basis }: CriteriaSheetProps) {
  const [open, setOpen] = useState(false);
  const week = weekLabel(basis.periodStart) ?? basis.periodStart;
  return (
    <>
      <button
        type="button"
        onClick={() => setOpen(true)}
        aria-haspopup="dialog"
        className="inline-flex min-h-11 items-center text-xs font-bold text-brand underline underline-offset-2 focus-visible:outline-2 focus-visible:outline-brand"
      >
        순위 산정 기준 보기
      </button>
      <BottomSheet
        open={open}
        onClose={() => setOpen(false)}
        title="순위 산정 기준"
        footer={
          <Button className="w-full" onClick={() => setOpen(false)}>
            확인
          </Button>
        }
      >
        <p className="text-sm text-muted">
          지금 보는 순위는 <b className="text-ink">{week}</b>({basis.periodStart.slice(5).replace("-", ".")}~
          {basis.periodEnd.slice(5).replace("-", ".")}) 관심도로 매겼어요.
        </p>
        <dl className="mt-4 flex flex-col gap-4">
          {criteriaItems(criteria).map((item) => (
            <div key={item.title}>
              <dt className="text-base font-bold text-ink">{item.title}</dt>
              <dd className="mt-1 text-sm break-keep text-ink">{item.body}</dd>
            </div>
          ))}
        </dl>
      </BottomSheet>
    </>
  );
}
