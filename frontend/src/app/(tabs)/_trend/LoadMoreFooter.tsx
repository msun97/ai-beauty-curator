import type { RefObject } from "react";

import { Button } from "@/components/ui/Button";

type LoadMoreFooterProps = {
  sentinel: RefObject<HTMLDivElement | null>;
  hasNext: boolean;
  loadingMore: boolean;
  loadError: string | null;
  onRetry: () => void;
};

/** 목록 끝: 자동 불러오기 감지 자리, 불러오는 중 표시, 실패 시 다시 시도 */
export function LoadMoreFooter({ sentinel, hasNext, loadingMore, loadError, onRetry }: LoadMoreFooterProps) {
  return (
    <div ref={sentinel} className="mt-4 flex flex-col items-center gap-2">
      {loadError && (
        <p role="alert" className="text-sm text-danger">
          {loadError}
        </p>
      )}
      {loadingMore && (
        <p aria-live="polite" className="text-sm text-muted">
          불러오는 중…
        </p>
      )}
      {hasNext && !loadingMore && loadError && (
        <Button variant="secondary" onClick={onRetry}>
          다시 시도
        </Button>
      )}
    </div>
  );
}
