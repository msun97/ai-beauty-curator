"use client";

import { useEffect, useRef } from "react";

/**
 * 제출을 마친 폼을, 사용자가 그 화면을 떠난 뒤 처음 상태로 되돌린다.
 *
 * cacheComponents를 켠 Next.js는 다녀간 화면을 지우지 않고 숨겨 두었다가(React Activity) 다시 보여준다.
 * 그래서 가입·로그인을 마치고 다른 화면으로 간 뒤 돌아오면 입력값과 "가입하는 중" 같은 상태가 그대로 남는다.
 * 숨겨질 때 effect가 정리되는 것을 이용해, 완료 표시가 있으면 그때 되돌린다.
 * 화면을 떠나는 순간에 되돌리므로 이동하는 동안 빈 폼이 잠깐 보이지 않는다.
 *
 * @returns 제출이 끝났을 때(화면 이동 직전) 부르는 함수
 */
export function useResetAfterLeave(reset: () => void): () => void {
  const completed = useRef(false);
  const latestReset = useRef(reset);

  useEffect(() => {
    latestReset.current = reset;
  });

  useEffect(
    () => () => {
      if (!completed.current) return;
      completed.current = false;
      latestReset.current();
    },
    [],
  );

  return () => {
    completed.current = true;
  };
}
