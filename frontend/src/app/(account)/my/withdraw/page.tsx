import type { Metadata } from "next";
import { Suspense } from "react";

import { getCurrentUser } from "@/lib/api/server";

import { WithdrawalForm } from "./WithdrawalForm";

export const metadata: Metadata = { title: "회원 탈퇴" };

/** 탈퇴하면 바로 지워지는 정보 (개인정보 처리방침의 보유 기간과 같게) */
const DELETED_ITEMS = [
  "계정 정보 (이메일, 닉네임, 비밀번호, 연결된 구글 계정)",
  "약관 동의 기록",
  "피부 프로필, 선호·기피 성분",
  "북마크, 비교 목록, 추천 결과와 피드백",
] as const;

/**
 * 회원 탈퇴 (FR-AUTH-04, FIX-012). 지워지는 정보를 먼저 보여주고, 본인 확인 뒤 최종 확인을 받는다.
 * 본인 확인은 비밀번호로, 비밀번호가 없는 구글 전용 계정은 구글로 다시 인증한다 (FIX-010).
 * 계정 종류는 요청마다 쿠키로 조회하므로 <Suspense> 안에서 불러온다 (cacheComponents).
 */
export default function WithdrawPage() {
  return (
    <main className="flex flex-1 flex-col px-screen pt-4">
      <h1 className="text-2xl font-bold">회원 탈퇴</h1>
      <section aria-labelledby="withdraw-notice" className="mt-6 rounded-card bg-surface-muted px-5 py-5">
        <h2 id="withdraw-notice" className="text-base font-bold">
          탈퇴하면 아래 정보가 바로 삭제돼요
        </h2>
        <ul className="mt-3 flex list-disc flex-col gap-1.5 pl-5 text-sm text-ink">
          {DELETED_ITEMS.map((item) => (
            <li key={item}>{item}</li>
          ))}
        </ul>
        <ul className="mt-4 flex flex-col gap-1.5 text-xs text-muted">
          <li>삭제한 정보는 되돌릴 수 없어요. 같은 이메일로 다시 가입해도 이전 정보는 복구되지 않아요.</li>
          <li>
            트렌드 집계에 쓰인 조회·북마크 같은 행동 기록은 누구의 기록인지 알 수 없는 상태로 남았다가, 수집일로부터
            1년 뒤 삭제돼요.
          </li>
        </ul>
      </section>
      <Suspense fallback={<div aria-hidden="true" className="mt-6 h-32 animate-pulse rounded-card bg-surface-muted" />}>
        <Withdrawal />
      </Suspense>
    </main>
  );
}

async function Withdrawal() {
  const user = await getCurrentUser();
  // 로그인이 풀렸으면(proxy는 쿠키 만료 시각만 본다) 비밀번호 화면을 보여주고, 제출 시 401로 로그인 화면에 보내진다
  return <WithdrawalForm hasPassword={user?.hasPassword ?? true} />;
}
