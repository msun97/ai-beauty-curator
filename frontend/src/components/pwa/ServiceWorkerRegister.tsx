"use client";

import { useEffect } from "react";

/**
 * 서비스 워커(public/sw.js) 등록 (NFR-UX-05). 운영 빌드에서만 한다:
 * 개발 서버에서 등록하면 고친 화면 대신 예전 것이 보이는 일이 생길 수 있다.
 * 화면을 다 그린 뒤 등록해 첫 화면을 늦추지 않는다. 등록에 실패해도 서비스는 그대로 쓸 수 있어 알리지 않는다.
 */
export function ServiceWorkerRegister() {
  useEffect(() => {
    if (process.env.NODE_ENV !== "production" || !("serviceWorker" in navigator)) return;
    const register = () => {
      navigator.serviceWorker.register("/sw.js", { scope: "/", updateViaCache: "none" }).catch(() => {});
    };
    if (document.readyState === "complete") register();
    else window.addEventListener("load", register, { once: true });
  }, []);
  return null;
}
