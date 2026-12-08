import "client-only";

import { CSRF_HEADER, CSRF_VALUE } from "@/lib/api/client";

/**
 * 상품 공유를 트렌드용 행동으로 남긴다 (FR-SHR-02, FR-TRD-03). 기록은 부가 기능이라 결과를 기다리지 않고 실패해도 알리지 않는다.
 * 비회원도 공유 버튼을 누르므로 apiFetch를 쓰지 않는다: 401이 로그인 만료 처리(재발급·안내)로 이어지면 안 된다.
 */
export function recordProductShare(productId: number): void {
  void fetch(`/api/products/${productId}/share`, {
    method: "POST",
    headers: { [CSRF_HEADER]: CSRF_VALUE },
    credentials: "same-origin",
    keepalive: true,
  }).catch(() => {});
}
