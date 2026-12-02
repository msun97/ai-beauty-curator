"use client";

import { useEffect, useState } from "react";

import { Icon } from "@/components/ui/Icon";
import { readPendingProfile } from "@/lib/profile/pendingProfile";

/**
 * 비회원 때 입력한 피부 프로필을 보관 중이면 가입 화면 위에 알린다 (FR-PRF-05).
 * 보관 값은 브라우저에만 있어, 서버 렌더링과 어긋나지 않게 화면이 붙은 뒤에 확인한다.
 */
export function PendingProfileNotice() {
  const [pending, setPending] = useState(false);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 브라우저 저장소 값을 한 번 읽는다
    setPending(readPendingProfile() !== null);
  }, []);

  if (!pending) return null;
  return (
    <div className="mb-6 flex gap-2 rounded-md bg-brand-light px-4 py-3 text-sm text-brand-dark">
      <Icon name="check" size={18} className="mt-0.5 shrink-0" />
      <p>입력하신 피부 프로필은 가입 후 그대로 저장돼요.</p>
    </div>
  );
}
