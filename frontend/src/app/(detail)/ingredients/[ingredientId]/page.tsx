import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";

import { getIngredient } from "@/lib/ingredient/getIngredient";
import { ingredientDescription } from "@/lib/og/describe";
import { parseId } from "@/lib/product/display";
import { OPEN_GRAPH_BASE } from "@/lib/site";

import { IngredientView } from "./IngredientView";

/**
 * 탭 제목과 공유 미리보기 (FR-SHR-02): 제목 "성분명 성분 정보", 설명은 영문명·다른 이름·포함 제품 수.
 * 미리보기 이미지는 같은 폴더의 opengraph-image.tsx가 만든다.
 */
export async function generateMetadata({ params }: PageProps<"/ingredients/[ingredientId]">): Promise<Metadata> {
  const id = parseId((await params).ingredientId);
  const ingredient = id === null ? null : await getIngredient(id).catch(() => null);
  if (!ingredient) return { title: "성분" };
  const title = `${ingredient.standardName} 성분 정보`;
  const description = ingredientDescription(ingredient);
  const path = `/ingredients/${ingredient.id}`;
  return {
    title,
    description,
    alternates: { canonical: path },
    openGraph: { ...OPEN_GRAPH_BASE, title, description, url: path },
    // 페이지의 twitter 설정은 루트 설정을 통째로 바꾸므로 카드 형식도 다시 지정한다
    twitter: { card: "summary_large_image", title, description },
  };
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
