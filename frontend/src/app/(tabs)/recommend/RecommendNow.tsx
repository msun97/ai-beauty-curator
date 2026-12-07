"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, useTransition } from "react";

import { Button } from "@/components/ui/Button";
import { Icon } from "@/components/ui/Icon";
import { TraceId } from "@/components/ui/TraceId";
import { ApiError, describeError, type ErrorDisplay } from "@/lib/api/errors";
import { requestRecommendation } from "@/lib/recommend/recommendApi";
import { toast } from "@/lib/toast";

import { RecommendSkeleton } from "./RecommendSkeleton";

/** 다시 불러오면 서버 화면이 알맞은 안내(프로필 입력·동의)를 보여주는 실패 */
const GATE_CODES = new Set(["SKIN_PROFILE_NOT_FOUND", "SKIN_DATA_CONSENT_REQUIRED"]);

type RecommendNowProps = {
  category: string | null;
  /**
   * - auto: 처음 그릴 때 바로 추천받는다 (아직 추천받은 적이 없을 때). 실패하면 이유와 다시 시도 버튼
   * - primary: 큰 "다시 추천받기" 버튼 (프로필·기준이 바뀌었을 때)
   * - compact: 글자 버튼 (추천받은 시각 옆)
   */
  mode: "auto" | "primary" | "compact";
  /** 새 추천을 받은 뒤 화면을 다시 불러오기 직전에 (바텀시트 닫기 등) */
  onSuccess?: () => void;
};

/** 지금 프로필로 새로 추천받고 화면을 다시 불러온다 (FR-REC-03). 버튼에서 실패하면 토스트로 알린다 */
export function RecommendNow({ category, mode, onSuccess }: RecommendNowProps) {
  const auto = mode === "auto";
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
        if (auto) setError(describeError(e));
        else toast.error(e);
        return;
      }
      onSuccess?.();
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

  if (mode === "primary") {
    return (
      <Button loading={pending} onClick={run} className="w-full">
        다시 추천받기
      </Button>
    );
  }
  return (
    <button
      type="button"
      onClick={run}
      disabled={pending}
      aria-busy={pending || undefined}
      className="inline-flex min-h-11 shrink-0 items-center gap-1 text-sm font-bold text-brand focus-visible:outline-2 focus-visible:outline-brand disabled:opacity-50"
    >
      {pending ? "추천받는 중…" : "다시 추천받기"}
    </button>
  );
}
