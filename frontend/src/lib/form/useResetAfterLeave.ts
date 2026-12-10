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

/**
 * 화면을 떠날 때마다(숨겨질 때) 무조건 처음 상태로 되돌린다.
 * 가입처럼 중간에 떠났다가 돌아오면 처음부터 다시 하는 게 자연스러운 흐름에 쓴다.
 * (인증을 마친 뒤 뒤로 가기로 떠났다가 회원가입을 다시 누르면 "인증 완료" 단계가 남아 있던 문제)
 */
export function useResetOnLeave(reset: () => void): void {
  const latestReset = useRef(reset);

  useEffect(() => {
    latestReset.current = reset;
  });

  useEffect(() => () => latestReset.current(), []);
}
