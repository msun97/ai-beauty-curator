"use client";

import { useEffect, useState } from "react";

import { AdminCard, Badge, EmptyState, TableSkeleton, formatDateTime } from "@/components/admin/AdminUi";
import { FormAlert } from "@/components/ui/FormAlert";
import { adminApi } from "@/lib/admin/adminApi";
import type { CollectionStatus, TrendCollectionBatch } from "@/lib/admin/types";
import { describeError } from "@/lib/api/errors";

const STATUS: Record<CollectionStatus, { label: string; tone: "neutral" | "success" | "danger" | "brand" }> = {
  RUNNING: { label: "수집 중", tone: "brand" },
  SUCCESS: { label: "성공", tone: "success" },
  PARTIAL: { label: "일부 실패", tone: "danger" },
  FAILED: { label: "실패", tone: "danger" },
};

/** 최근 주간 수집 10회 */
export function CollectionHistory() {
  const [batches, setBatches] = useState<TrendCollectionBatch[] | null>(null);
  const [error, setError] = useState<ReturnType<typeof describeError> | null>(null);

  useEffect(() => {
    adminApi
      .trendCollections()
      .then(setBatches)
      .catch((e) => {
        setError(describeError(e));
        setBatches([]);
      });
  }, []);

  return (
    <AdminCard title="최근 수집" description="네이버 데이터랩에서 주간 검색량을 가져온 기록이에요.">
      {error && <FormAlert message={error.message} traceId={error.traceId} />}
      {batches === null ? (
        <TableSkeleton rows={3} label="수집 기록을 불러오는 중" />
      ) : batches.length === 0 ? (
        <EmptyState message="아직 수집한 적이 없어요. 키워드 그룹을 등록하면 다음 월요일에 첫 수집을 해요." />
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full min-w-[640px] text-left text-sm">
            <thead className="border-b border-line text-xs text-muted">
              <tr>
                <th scope="col" className="py-2 pr-4 font-medium">기간</th>
                <th scope="col" className="py-2 pr-4 font-medium">결과</th>
                <th scope="col" className="py-2 pr-4 text-right font-medium">요청 수</th>
                <th scope="col" className="py-2 pr-4 font-medium">시작</th>
                <th scope="col" className="py-2 font-medium">오류</th>
              </tr>
            </thead>
            <tbody>
              {batches.map((batch) => (
                <tr key={batch.id} className="border-b border-line last:border-0">
                  <td className="py-3 pr-4 whitespace-nowrap tabular-nums">
                    {batch.periodStart} ~ {batch.periodEnd}
                  </td>
                  <td className="py-3 pr-4">
                    <Badge tone={STATUS[batch.status].tone}>{STATUS[batch.status].label}</Badge>
                  </td>
                  <td className="py-3 pr-4 text-right tabular-nums">{batch.requestCount}</td>
                  <td className="py-3 pr-4 whitespace-nowrap text-muted tabular-nums">{formatDateTime(batch.startedAt)}</td>
                  <td className="py-3 text-xs text-pretty text-danger">{batch.errorMessage ?? ""}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </AdminCard>
  );
}
