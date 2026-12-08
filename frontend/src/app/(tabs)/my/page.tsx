import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";
import { Suspense } from "react";

import { LogoutButton } from "@/components/auth/LogoutButton";
import { SkinConsentCard } from "@/components/auth/SkinConsentCard";
import { Icon } from "@/components/ui/Icon";
import { getCurrentUser, serverApi } from "@/lib/api/server";
import { loginPath } from "@/lib/auth/nextPath";
import { SKIN_CONSENT_PATH, type SkinDataConsent } from "@/lib/auth/skinConsent";
import { EDIT_PATH, INGREDIENTS_PATH, ONBOARDING_PATH } from "@/lib/profile/paths";
import { getMySkinProfile } from "@/lib/profile/server";
import { publicSiteHost } from "@/lib/site";

import { ProfileShareCard } from "./ProfileShareCard";

export const metadata: Metadata = { title: "마이" };

/**
 * 약관·처리방침 링크 (FIX-005).
 * 개인정보 처리방침은 이용자가 쉽게 알아볼 수 있게 굵게 표시한다 (개인정보 처리방침 작성지침).
 */
const LEGAL_LINKS = [
  { href: "/terms", label: "서비스 이용약관", strong: false },
  { href: "/privacy", label: "개인정보 처리방침", strong: true },
] as const;

/**
 * 마이 화면. 로그인해야 볼 수 있다 (proxy가 비회원을 로그인 화면으로 보냄).
 * 제목은 바로 보여주고, 내 정보는 요청마다 쿠키로 조회하므로 <Suspense> 안에서 불러온다 (cacheComponents).
 */
export default function MyPage() {
  return (
    <main className="flex flex-1 flex-col px-screen pt-8 pb-8">
      <h1 className="text-2xl font-bold">마이</h1>
      <Suspense fallback={<ProfileSkeleton />}>
        <MyProfile />
      </Suspense>
      <section aria-labelledby="my-menu" className="mt-8">
        <h2 id="my-menu" className="sr-only">
          메뉴
        </h2>
        <Suspense fallback={<SectionSkeleton label="피부 프로필을 불러오는 중" />}>
          <SkinProfileMenu />
        </Suspense>
        <Link
          href={INGREDIENTS_PATH}
          className="mt-3 flex min-h-14 items-center justify-between gap-3 rounded-card border border-line px-5 text-base font-bold hover:bg-surface-muted focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
        >
          선호·기피 성분 관리
          <Icon name="chevronRight" size={18} className="shrink-0 text-subtle" />
        </Link>
      </section>
      <div className="mt-4">
        <Suspense fallback={<SectionSkeleton label="동의 상태를 불러오는 중" />}>
          <SkinConsent />
        </Suspense>
      </div>
      <nav aria-labelledby="my-legal" className="mt-8">
        <h2 id="my-legal" className="mb-2 text-sm font-bold text-muted">
          약관 및 정책
        </h2>
        <ul className="divide-y divide-line rounded-card border border-line">
          {LEGAL_LINKS.map((link) => (
            <li key={link.href}>
              <Link
                href={link.href}
                className={`flex min-h-12 items-center justify-between gap-2 px-5 text-base hover:bg-surface-muted focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brand ${link.strong ? "font-bold" : ""}`}
              >
                {link.label}
                <Icon name="chevronRight" size={18} className="text-subtle" />
              </Link>
            </li>
          ))}
        </ul>
      </nav>
      {/* 회원 탈퇴 (FIX-012). 실수로 누르지 않게 눈에 덜 띄는 링크로 둔다 */}
      <Link
        href="/my/withdraw"
        className="mt-6 inline-flex min-h-11 items-center self-center rounded-md px-3 text-sm text-muted underline underline-offset-2 hover:text-ink focus-visible:outline-2 focus-visible:outline-brand"
      >
        회원 탈퇴
      </Link>
    </main>
  );
}

/**
 * 내 정보와 로그아웃. 쿠키가 무효면(401) 로그인으로 보낸다.
 * 그 밖의 실패는 이 칸에만 알린다: 화면 전체를 오류로 바꾸면 약관·탈퇴 메뉴까지 쓸 수 없게 된다.
 */
async function MyProfile() {
  let user;
  try {
    user = await getCurrentUser();
  } catch {
    return <SectionError className="mt-6" message="내 정보를 불러오지 못했어요." />;
  }
  // 쿠키는 살아 보였지만 백엔드가 무효라고 한 경우 (proxy는 쿠키 만료 시각만 본다)
  if (!user) {
    redirect(loginPath("/my"));
  }
  return (
    <section aria-label="내 정보" className="mt-6 flex flex-col gap-4">
      <div className="flex items-center gap-4 rounded-card bg-surface px-5 py-5 shadow-card">
        <div
          aria-hidden="true"
          className="flex size-12 shrink-0 items-center justify-center rounded-full bg-brand-light font-display text-lg font-bold text-brand"
        >
          {Array.from(user.nickname)[0]?.toUpperCase()}
        </div>
        <div className="min-w-0">
          <p className="truncate text-lg font-bold">{user.nickname}</p>
          <p className="truncate text-sm text-muted">{user.email}</p>
        </div>
      </div>
      <LogoutButton />
    </section>
  );
}

/**
 * 피부 프로필 메뉴. 입력 전이면 입력을 권하고, 입력했으면 요약을 보여준다.
 * 입력했으면 수정 화면(섹션별 한 화면)으로, 아직이면 단계형 입력으로 보낸다. 불러오지 못하면 그렇다고 알린다.
 * 입력했으면 아래에 프로필 카드 공유(FR-SHR-04)를 둔다.
 */
async function SkinProfileMenu() {
  const [profile, user] = await Promise.all([
    getMySkinProfile().catch(() => undefined),
    getCurrentUser().catch(() => null),
  ]);
  if (profile === undefined) return <SectionError message="피부 프로필을 불러오지 못했어요." />;
  const summary = profile
    ? [profile.skinType.name, profile.sensitive ? "민감" : null, ...profile.concerns.map((c) => c.name)]
        .filter(Boolean)
        .join(" · ")
    : "피부 타입과 고민을 알려 주면 맞는 제품을 찾아 드려요";
  return (
    <>
      <Link
        href={profile ? EDIT_PATH : `${ONBOARDING_PATH}?next=${encodeURIComponent("/my")}`}
        className="flex min-h-[76px] items-center justify-between gap-3 rounded-card border border-line px-5 py-4 hover:bg-surface-muted focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
      >
        <span className="min-w-0">
          <span className="block text-base font-bold">{profile ? "피부 프로필" : "피부 프로필 입력하기"}</span>
          <span className="mt-0.5 block truncate text-sm text-muted">{summary}</span>
        </span>
        <Icon name="chevronRight" size={18} className="shrink-0 text-subtle" />
      </Link>
      {profile && <ProfileShareCard profile={profile} nickname={user?.nickname ?? null} siteHost={publicSiteHost()} />}
    </>
  );
}

/** 피부 정보 동의 상태 (FIX-013). 불러오지 못하면 그렇다고 알린다 (로그인 만료는 내 정보 칸이 처리) */
async function SkinConsent() {
  const consent = await serverApi.get<SkinDataConsent>(SKIN_CONSENT_PATH).catch(() => null);
  return consent ? <SkinConsentCard initial={consent} /> : <SectionError message="피부 정보 이용 동의 상태를 불러오지 못했어요." />;
}

/** 칸 하나를 불러오지 못했을 때. 다시 시도는 이 화면을 새로 불러온다 */
function SectionError({ message, className = "" }: { message: string; className?: string }) {
  return (
    <p
      role="alert"
      className={`flex min-h-14 flex-wrap items-center justify-between gap-x-3 gap-y-1 rounded-card bg-surface-muted px-5 py-3 text-sm text-ink ${className}`}
    >
      {message}
      <a href="/my" className="font-bold text-brand underline underline-offset-2">
        다시 시도
      </a>
    </p>
  );
}

function SectionSkeleton({ label }: { label: string }) {
  return (
    <div
      aria-busy="true"
      aria-label={label}
      className="h-[76px] animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none"
    />
  );
}

function ProfileSkeleton() {
  return (
    <div aria-busy="true" aria-label="내 정보를 불러오는 중" className="mt-6 flex flex-col gap-4">
      <div className="h-[88px] animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
      <div className="h-12 animate-pulse rounded-md bg-surface-muted motion-reduce:animate-none" />
    </div>
  );
}
