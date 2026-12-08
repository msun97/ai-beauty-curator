"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useSyncExternalStore } from "react";

import { Icon } from "@/components/ui/Icon";

function subscribe(listener: () => void): () => void {
  window.addEventListener("online", listener);
  window.addEventListener("offline", listener);
  return () => {
    window.removeEventListener("online", listener);
    window.removeEventListener("offline", listener);
  };
}

/**
 * 열려 있는 화면에서 연결이 끊기면 위쪽에 띠로 알린다 (NFR-UX-05).
 * 연결이 끊긴 채 새로 여는 화면은 서비스 워커가 오프라인 안내 페이지로 대신한다.
 * 다시 연결되면 띠를 내리고 서버 화면을 다시 불러와, 끊긴 동안 못 받은 내용을 채운다.
 * Next의 useOffline은 실험 기능이라 쓰지 않고 브라우저의 online·offline 이벤트로 직접 판단한다.
 */
export function OfflineBanner() {
  const router = useRouter();
  const offline = useSyncExternalStore(
    subscribe,
    () => !navigator.onLine,
    () => false,
  );
  const wasOffline = useRef(false);

  useEffect(() => {
    if (offline) {
      wasOffline.current = true;
    } else if (wasOffline.current) {
      wasOffline.current = false;
      router.refresh();
    }
  }, [offline, router]);

  if (!offline) return null;
  return (
    <div
      role="status"
      className="fixed inset-x-0 top-0 z-50 mx-auto flex w-full max-w-app items-center justify-center gap-2 bg-ink-strong px-screen pt-[calc(env(safe-area-inset-top)+8px)] pb-2 text-sm text-white"
    >
      <Icon name="info" size={16} className="shrink-0" />
      인터넷 연결이 끊겼어요. 연결되면 다시 불러올게요.
    </div>
  );
}
