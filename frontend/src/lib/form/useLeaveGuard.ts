"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useRef, useState } from "react";

type PendingLeave = { kind: "back" } | { kind: "link"; href: string };

/**
 * 저장하지 않은 변경이 있을 때 화면을 떠나기 전에 확인한다.
 * - 새로고침·탭 닫기·주소 직접 입력: 브라우저 기본 확인창 (beforeunload)
 * - 뒤로 가기(헤더 버튼·휴대폰 뒤로 가기): 기록을 하나 더 쌓아 두고, 돌아오면 확인 시트를 연다
 * - 화면 안의 링크: 이동을 멈추고 확인 시트를 연다
 * 확인하면 leave()로 원래 하려던 이동을 이어 간다. 저장에 성공했으면 disable() 후 이동한다.
 */
export function useLeaveGuard(enabled: boolean) {
  const router = useRouter();
  const [pending, setPending] = useState<PendingLeave | null>(null);
  const active = useRef(enabled);
  const trapped = useRef(false);

  useEffect(() => {
    active.current = enabled;
    if (!enabled) return;

    const onBeforeUnload = (event: BeforeUnloadEvent) => {
      event.preventDefault();
    };

    // 뒤로 가기를 한 번 받아 낼 기록. 같은 주소라 화면은 바뀌지 않는다
    if (!trapped.current) {
      window.history.pushState(window.history.state, "", window.location.href);
      trapped.current = true;
    }
    const onPopState = () => {
      if (!active.current) return;
      // 받아 낸 기록이 빠졌으니 다시 쌓고, 확인 시트를 연다
      window.history.pushState(window.history.state, "", window.location.href);
      setPending({ kind: "back" });
    };

    const onClick = (event: MouseEvent) => {
      if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey) return;
      const anchor = (event.target as Element | null)?.closest?.("a[href]") as HTMLAnchorElement | null;
      if (!anchor || anchor.target === "_blank" || anchor.hasAttribute("download")) return;
      const url = new URL(anchor.href, window.location.href);
      if (url.origin !== window.location.origin) return;
      event.preventDefault();
      event.stopPropagation();
      setPending({ kind: "link", href: `${url.pathname}${url.search}${url.hash}` });
    };

    window.addEventListener("beforeunload", onBeforeUnload);
    window.addEventListener("popstate", onPopState);
    document.addEventListener("click", onClick, true);
    return () => {
      window.removeEventListener("beforeunload", onBeforeUnload);
      window.removeEventListener("popstate", onPopState);
      document.removeEventListener("click", onClick, true);
    };
  }, [enabled]);

  /** 확인 없이 떠날 수 있게 한다 (저장 성공 후) */
  const disable = useCallback(() => {
    active.current = false;
  }, []);

  /** 확인 시트에서 "나가기": 하려던 이동을 이어 간다 */
  const leave = useCallback(() => {
    const target = pending;
    active.current = false;
    setPending(null);
    if (!target) return;
    if (target.kind === "link") {
      router.push(target.href);
    } else {
      // 받아 낸 기록과 이 화면의 기록을 함께 건너뛴다
      window.history.go(-2);
    }
  }, [pending, router]);

  /** 확인 시트에서 "계속 수정" */
  const stay = useCallback(() => setPending(null), []);

  return { confirmOpen: pending !== null, leave, stay, disable };
}
