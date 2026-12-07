import type { Metadata } from "next";
import { notFound, redirect } from "next/navigation";
import { Suspense } from "react";

import { getCurrentUser } from "@/lib/api/server";
import { loginPath } from "@/lib/auth/nextPath";
import { loadCompat } from "@/lib/compat/compat.server";
import { compatPath } from "@/lib/compat/paths";
import { parseId } from "@/lib/product/display";
import { getProduct } from "@/lib/product/getProduct";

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
  const [product, state, user] = await Promise.all([
    getProduct(id),
    loadCompat(id),
    getCurrentUser().catch(() => null),
  ]);
  if (!product || state.kind === "notFound") notFound();
  if (state.kind === "guest") redirect(loginPath(compatPath(id)));
  // 그 밖의 실패는 (detail)/error.tsx가 다시 시도 화면을 보여준다 (헤더는 남는다)
  if (state.kind === "unavailable") throw state.error;
  if (state.kind !== "ready") throw new Error(`궁합을 볼 수 없는 상태: ${state.kind}`);
  return <CompatView product={product} result={state.result} nickname={user?.nickname ?? null} />;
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
