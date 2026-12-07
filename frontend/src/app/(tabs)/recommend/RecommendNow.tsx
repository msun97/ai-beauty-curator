"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, useTransition } from "react";

import { Button } from "@/components/ui/Button";
import { Icon } from "@/components/ui/Icon";
import { TraceId } from "@/components/ui/TraceId";
import { ApiError, describeError, type ErrorDisplay } from "@/lib/api/errors";
import { requestRecommendation } from "@/lib/recommend/recommendApi";

import { RecommendSkeleton } from "./RecommendSkeleton";

/** 다시 불러오면 서버 화면이 알맞은 안내(프로필 입력·동의)를 보여주는 실패 */
const GATE_CODES = new Set(["SKIN_PROFILE_NOT_FOUND", "SKIN_DATA_CONSENT_REQUIRED"]);

/**
 * 지금 프로필로 새로 추천받고 화면을 다시 불러온다 (FR-REC-03).
 * auto면 처음 그릴 때 바로 추천받는다 (아직 추천받은 적이 없을 때). 실패하면 이유와 다시 시도 버튼을 보여준다.
 */
export function RecommendNow({ category, auto = false }: { category: string | null; auto?: boolean }) {
  const router = useRouter();
  const [pending, startTransition] = useTransition();
  const [error, setError] = useState<ErrorDisplay | null>(null);
  const started = useRef(false);

  function run() {
    setError(null);
    startTransition(async () => {
      try {
        await requestRecommendation(category);
      } catch (e) {
        if (e instanceof ApiError && GATE_CODES.has(e.code)) {
          router.refresh();
          return;
        }
        setError(describeError(e));
        return;
      }
      router.refresh();
    });
  }

  useEffect(() => {
    // 개발 모드에서 효과가 두 번 돌아도 한 번만 추천받는다
    if (!auto || started.current) return;
    started.current = true;
    run();
    // 처음 그릴 때 한 번만 (auto·run이 바뀌어도 다시 추천받지 않는다)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // 자동으로 추천받는 중에는 (성공하면 서버 화면이 결과로 바뀔 때까지) 자리 표시를 둔다
  if (auto && !error) {
    return <RecommendSkeleton withTabs={false} label="내 피부에 맞는 제품을 고르는 중" />;
  }

  if (error) {
    return (
      <div role="alert" className="mx-screen mt-6 flex flex-col items-center rounded-card bg-surface-muted px-5 py-8 text-center">
        <Icon name="alert" size={28} className="text-danger" />
        <h2 className="mt-3 text-base font-bold text-ink">추천받지 못했어요</h2>
        <p className="mt-1.5 text-sm text-muted">{error.message}</p>
        <TraceId value={error.traceId} className="mt-2" />
        <Button variant="secondary" className="mt-5" loading={pending} onClick={run}>
          다시 시도
        </Button>
      </div>
    );
  }

  return (
    <Button variant="secondary" loading={pending} onClick={run}>
      다시 추천받기
    </Button>
  );
}
