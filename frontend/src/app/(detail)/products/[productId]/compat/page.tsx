import type { Metadata } from "next";
import { notFound, redirect } from "next/navigation";
import Link from "next/link";
import { Suspense } from "react";

import { buttonClassName } from "@/components/ui/Button";
import { ErrorState } from "@/components/ui/ErrorState";

import { getCurrentUser } from "@/lib/api/server";
import { loginPath } from "@/lib/auth/nextPath";
import { loadCompat } from "@/lib/compat/compat.server";
import { compatPath } from "@/lib/compat/paths";
import { parseId } from "@/lib/product/display";
import { getProduct } from "@/lib/product/getProduct";
import { EDIT_PATH, ONBOARDING_PATH } from "@/lib/profile/paths";
import { getMySkinProfile } from "@/lib/profile/server";

import { CompatView } from "./CompatView";

/** 사람마다 다른 결과라 검색에 노출하지 않는다 */
export const metadata: Metadata = { title: "피부 궁합", robots: { index: false, follow: false } };

/**
 * 궁합 상세 (FR-REC-01·02·09). 로그인 필요: 비회원은 로그인 화면으로 보내고, 마치면 이 화면으로 돌아온다.
 * /products를 PROTECTED_PATHS에 넣으면 상품 상세까지 막히므로 proxy 대신 여기서 처리한다.
 */
export default function CompatPage(props: PageProps<"/products/[productId]/compat">) {
  return (
    <Suspense fallback={<CompatSkeleton />}>
      <CompatContent params={props.params} />
    </Suspense>
  );
}

async function CompatContent({ params }: Pick<PageProps<"/products/[productId]/compat">, "params">) {
  const id = parseId((await params).productId);
  if (id === null) notFound();
  const [product, state, user, profile] = await Promise.all([
    getProduct(id),
    loadCompat(id),
    getCurrentUser().catch(() => null),
    // 공유 카드에 넣을 피부 정보. 비회원·실패여도 궁합 화면은 그린다 (카드는 피부 정보 없이 만든다)
    getMySkinProfile().catch(() => null),
  ]);
  if (!product || state.kind === "notFound") notFound();
  if (state.kind === "guest") redirect(loginPath(compatPath(id)));
  // 그 밖의 실패는 (detail)/error.tsx가 다시 시도 화면을 보여준다 (헤더는 남는다)
  if (state.kind === "unavailable") throw state.error;
  if (state.kind === "noProfile") return <NoProfile productId={id} />;
  if (state.kind === "noConsent") return <NoConsent productId={id} />;
  return (
    <CompatView product={product} result={state.result} nickname={user?.nickname ?? null} profile={profile} />
  );
}

/** 피부 프로필이 없음: 입력하면 이 화면으로 돌아온다 */
function NoProfile({ productId }: { productId: number }) {
  return (
    <ErrorState
      icon="user"
      title="피부 프로필이 필요해요"
      description={"피부 타입과 고민을 알려주시면\n이 제품과의 궁합과 이유를 알려드려요."}
      actions={
        <>
          <Link
            href={`${ONBOARDING_PATH}?next=${encodeURIComponent(compatPath(productId))}`}
            className={buttonClassName("primary")}
          >
            피부 프로필 입력하기
          </Link>
          <Link href={`/products/${productId}`} className={buttonClassName("secondary")}>
            상품으로 돌아가기
          </Link>
        </>
      }
    />
  );
}

/** 피부 정보 이용 동의를 철회함: 프로필 수정 화면에서 다시 동의할 수 있다 */
function NoConsent({ productId }: { productId: number }) {
  return (
    <ErrorState
      icon="info"
      title="피부 정보 이용 동의가 필요해요"
      description={"궁합은 피부 프로필로 계산해요.\n피부 정보 이용에 동의하면 다시 볼 수 있어요."}
      actions={
        <>
          <Link href={EDIT_PATH} className={buttonClassName("primary")}>
            동의하러 가기
          </Link>
          <Link href={`/products/${productId}`} className={buttonClassName("secondary")}>
            상품으로 돌아가기
          </Link>
        </>
      }
    />
  );
}

function CompatSkeleton() {
  return (
    <main aria-busy="true" aria-label="궁합을 계산하는 중" className="flex flex-1 flex-col gap-4 px-screen pt-6">
      <div className="mx-auto h-5 w-1/2 animate-pulse rounded-sm bg-surface-muted motion-reduce:animate-none" />
      <div className="mx-auto h-8 w-2/3 animate-pulse rounded-sm bg-surface-muted motion-reduce:animate-none" />
      <div className="mt-4 h-64 animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
    </main>
  );
}
