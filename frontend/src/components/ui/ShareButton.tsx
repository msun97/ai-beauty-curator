"use client";

import { Icon } from "./Icon";
import { recordProductShare } from "@/lib/share/recordShare";
import { toast } from "@/lib/toast";

/**
 * 공유 버튼 (상품·성분 상세, FR-PRD-02). 휴대폰처럼 기본 공유 창이 있으면 그걸 띄우고, 없으면(데스크톱) 링크를 복사한다.
 * 공유 창을 사용자가 닫은 것은 오류가 아니라 조용히 넘어간다. 링크 미리보기(OG)는 opengraph-image가 만든다.
 * 상품이면(productId) 공유 창을 띄웠거나 링크를 복사했을 때 트렌드용 공유 행동을 남긴다 (FR-SHR-02, FR-TRD-03).
 */
export function ShareButton({ title, productId }: { title: string; productId?: number }) {
  const recorded = () => {
    if (productId !== undefined) recordProductShare(productId);
  };

  async function share() {
    const url = window.location.href;
    if (typeof navigator.share === "function") {
      try {
        await navigator.share({ title, url });
        recorded();
        return;
      } catch (e) {
        if (e instanceof DOMException && e.name === "AbortError") return;
        // 공유 창을 띄울 수 없으면 링크 복사로 넘어간다
      }
    }
    try {
      await navigator.clipboard.writeText(url);
      toast.success("링크를 복사했어요.");
      recorded();
    } catch {
      toast.error("링크를 복사하지 못했어요. 주소창의 링크를 직접 복사해 주세요.");
    }
  }

  return (
    <button
      type="button"
      onClick={share}
      aria-label="공유하기"
      className="flex size-11 shrink-0 items-center justify-center rounded-full text-ink hover:bg-surface-muted focus-visible:outline-2 focus-visible:outline-brand"
    >
      <Icon name="share" size={20} />
    </button>
  );
}
