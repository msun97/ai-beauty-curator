import Link from "next/link";

import { CompatBadge } from "@/components/product/CompatBadge";
import { CompatNotice } from "@/components/product/CompatNotice";
import { buttonClassName } from "@/components/ui/Button";
import { Icon } from "@/components/ui/Icon";
import { getCurrentUser } from "@/lib/api/server";
import { loginPath } from "@/lib/auth/nextPath";
import { compatHeadline } from "@/lib/compat/display";
import { loadCompat } from "@/lib/compat/compat.server";
import { compatPath } from "@/lib/compat/paths";
import { ONBOARDING_PATH } from "@/lib/profile/paths";

/**
 * 상품 상세의 궁합 박스 (FR-REC-01·02, FR-AUTH-03, FR-PRF-05).
 * - 궁합이 나오면 배지·제목·이유 한 줄을 보여주고, 누르면 궁합 상세로 간다
 * - 비회원은 "내 피부와 궁합 보기" (프로필을 먼저 입력하고 가입하면 저장된다)
 * - 프로필 없음·동의 철회는 안내, 그 밖의 실패는 박스를 숨긴다 (상품 정보는 그대로)
 * 데이터가 부족한 상품은 부르지 않는다 (상세의 데이터 부족 안내가 이 자리를 대신한다, FR-PRD-03).
 */
export async function CompatBox({ productId }: { productId: number }) {
  const here = `/products/${productId}`;
  const [state, user] = await Promise.all([loadCompat(productId), getCurrentUser().catch(() => null)]);

  if (state.kind === "guest") return <GuestCompatBox productId={productId} />;
  if (state.kind !== "ready") {
    return state.kind === "noProfile" || state.kind === "noConsent" ? (
      <CompatNotice gate={state.kind} returnTo={here} className="mt-6" />
    ) : null;
  }

  const { result } = state;
  return (
    <section aria-label="내 피부와의 궁합" className="mt-6">
      <Link
        href={compatPath(productId)}
        className="flex items-center gap-3 rounded-card border border-line bg-surface px-5 py-4 shadow-soft transition-colors hover:border-line-strong focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
      >
        <div className="min-w-0 flex-1">
          <CompatBadge code={result.badge.code} label={result.badge.label} large />
          <h2 className="mt-2 text-base font-bold break-keep text-ink">
            {compatHeadline(result.badge.code, user?.nickname)}
          </h2>
          <p className="mt-0.5 text-sm break-keep text-muted">{result.reason}</p>
        </div>
        <span className="sr-only">궁합 근거 자세히 보기</span>
        <Icon name="chevronRight" size={20} className="shrink-0 text-subtle" />
      </Link>
    </section>
  );
}

/**
 * 비회원용: 프로필을 입력하면 궁합과 이유를 알려준다 (FR-PRF-05).
 * 온보딩 → 가입을 마치면 입력한 프로필이 저장되고 이 상품의 궁합 상세로 돌아온다.
 */
function GuestCompatBox({ productId }: { productId: number }) {
  return (
    <section aria-labelledby="guest-compat" className="mt-6 rounded-card bg-brand-tint px-5 py-5">
      <div className="flex items-start gap-3">
        <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-surface text-brand">
          <Icon name="sparkle" size={22} />
        </span>
        <div className="min-w-0">
          <h2 id="guest-compat" className="text-base font-bold text-ink">
            내 피부에는 잘 맞을까요?
          </h2>
          <p className="mt-0.5 text-sm break-keep text-muted">피부 프로필을 입력하면 궁합과 이유를 알려드려요.</p>
        </div>
      </div>
      <Link
        href={`${ONBOARDING_PATH}?next=${encodeURIComponent(compatPath(productId))}`}
        className={buttonClassName("primary", "mt-4 w-full gap-1")}
      >
        내 피부와 궁합 보기
        <Icon name="chevronRight" size={16} />
      </Link>
      <p className="mt-3 text-center text-sm text-muted">
        이미 회원이에요?{" "}
        <Link href={loginPath(compatPath(productId))} className="font-bold text-brand underline underline-offset-2">
          로그인
        </Link>
      </p>
    </section>
  );
}
