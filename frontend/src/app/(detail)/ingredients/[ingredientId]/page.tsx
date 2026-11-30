import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";

import { getIngredient } from "@/lib/ingredient/getIngredient";
import { parseId } from "@/lib/product/display";

import { IngredientView } from "./IngredientView";

/** 브라우저 탭 제목: 성분 표준명. 공유 미리보기(OG)는 별도 작업에서 붙인다 */
export async function generateMetadata({ params }: PageProps<"/ingredients/[ingredientId]">): Promise<Metadata> {
  const id = parseId((await params).ingredientId);
  const ingredient = id === null ? null : await getIngredient(id).catch(() => null);
  return { title: ingredient ? ingredient.standardName : "성분" };
}

/**
 * 성분 상세 (FR-ING-01~03). 주소(params, searchParams)를 읽는 부분은 <Suspense> 안에 둬서 화면 뼈대가 바로 보이게 한다.
 * 검색 관심도 카드는 검색어 트렌드 수집(5주차) 이후에 추가한다.
 */
export default function IngredientPage(props: PageProps<"/ingredients/[ingredientId]">) {
  return (
    <Suspense fallback={<IngredientSkeleton />}>
      <IngredientContent params={props.params} searchParams={props.searchParams} />
    </Suspense>
  );
}

async function IngredientContent({
  params,
  searchParams,
}: Pick<PageProps<"/ingredients/[ingredientId]">, "params" | "searchParams">) {
  const id = parseId((await params).ingredientId);
  if (id === null) notFound();
  const ingredient = await getIngredient(id);
  if (!ingredient) notFound();
  return <IngredientView ingredient={ingredient} searchParams={await searchParams} />;
}

function IngredientSkeleton() {
  return (
    <main aria-busy="true" aria-label="성분 정보를 불러오는 중" className="flex flex-1 flex-col gap-4 px-screen pt-4">
      <div className="h-8 w-2/3 animate-pulse rounded-sm bg-surface-muted motion-reduce:animate-none" />
      <div className="h-5 w-1/2 animate-pulse rounded-sm bg-surface-muted motion-reduce:animate-none" />
      <div className="h-32 animate-pulse rounded-card bg-surface-muted motion-reduce:animate-none" />
    </main>
  );
}
