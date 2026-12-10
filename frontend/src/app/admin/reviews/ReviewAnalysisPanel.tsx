"use client";

import { useEffect, useState } from "react";

import { AdminCard, formatDateTime } from "@/components/admin/AdminUi";
import { Button } from "@/components/ui/Button";
import { FormAlert } from "@/components/ui/FormAlert";
import { adminApi } from "@/lib/admin/adminApi";
import type { ReviewAnalysisState } from "@/lib/admin/types";
import { describeError } from "@/lib/api/errors";
import { toast } from "@/lib/toast";

/** AI 리뷰 분석 현황과 실행 (FR-ADM-07). 실행은 백그라운드에서 돌고, 끝나면 새로고침으로 결과를 본다 */
export function ReviewAnalysisPanel() {
  const [state, setState] = useState<ReviewAnalysisState | null>(null);
  const [error, setError] = useState<ReturnType<typeof describeError> | null>(null);
  const [busy, setBusy] = useState<"run" | "retry" | null>(null);
  // 실행·새로고침 때마다 올려 현황을 다시 불러온다
  const [version, setVersion] = useState(0);
  const [refreshing, setRefreshing] = useState(true);

  useEffect(() => {
    let cancelled = false;
    adminApi
      .analysisStatus()
      .then(
        (result) => {
          if (cancelled) return;
          setState(result);
          setError(null);
        },
        (e) => !cancelled && setError(describeError(e)),
      )
      .finally(() => !cancelled && setRefreshing(false));
    return () => {
      cancelled = true;
    };
  }, [version]);

  function refresh() {
    setRefreshing(true);
    setVersion((v) => v + 1);
  }

  async function act(kind: "run" | "retry") {
    setBusy(kind);
    try {
      if (kind === "run") {
        await adminApi.runAnalysis();
        toast.success("분석을 시작했어요. 잠시 뒤 새로고침해 주세요.");
      } else {
        const result = await adminApi.retryFailedAnalysis();
        toast.success(`실패한 리뷰 ${result.requeued}개를 다시 분석해요.`);
      }
      refresh();
    } catch (e) {
      toast.error(e);
    } finally {
      setBusy(null);
    }
  }

  const counts = state?.reviews;
  return (
    <AdminCard title="AI 분석" description="대기 중인 리뷰를 분석하고, 상품별 요약·주제별 집계를 다시 만들어요.">
      {error && <FormAlert message={error.message} traceId={error.traceId} />}
      <dl className="grid grid-cols-2 gap-3">
        {[
          { label: "대기", value: counts?.pending },
          { label: "완료", value: counts?.done },
          { label: "실패", value: counts?.failed },
          { label: "제외", value: counts?.excluded },
        ].map((item) => (
          <div key={item.label} className="rounded-md bg-surface-muted px-3 py-2">
            <dt className="text-xs text-muted">{item.label}</dt>
            <dd className="text-lg font-bold text-ink-strong tabular-nums">{item.value ?? "-"}</dd>
          </div>
        ))}
      </dl>
      <p className="mt-3 text-xs text-pretty text-muted">
        {state?.running
          ? "지금 분석하고 있어요."
          : state?.lastRun
            ? `마지막 실행 ${formatDateTime(state.lastRun.finishedAt)} · 요약 ${state.lastRun.summariesCreated}개 생성${state.lastRun.stopReason ? ` · ${state.lastRun.stopReason}` : ""}`
            : "서버가 켜진 뒤 아직 실행하지 않았어요."}
      </p>
      <div className="mt-4 flex flex-col gap-2">
        <Button loading={busy === "run"} disabled={state?.running} onClick={() => act("run")} className="w-full">
          지금 분석하기
        </Button>
        <div className="flex gap-2">
          <Button variant="secondary" loading={busy === "retry"} disabled={state?.running || !counts?.failed} onClick={() => act("retry")} className="min-h-11 flex-1 text-sm">
            실패한 리뷰 다시 분석
          </Button>
          <Button variant="ghost" loading={refreshing} onClick={refresh} className="min-h-11 text-sm">
            새로고침
          </Button>
        </div>
      </div>
    </AdminCard>
  );
}
