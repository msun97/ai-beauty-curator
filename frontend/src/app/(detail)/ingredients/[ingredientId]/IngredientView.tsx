import type { IngredientDetail } from "@/lib/ingredient/types";

type IngredientViewProps = {
  ingredient: IngredientDetail;
  searchParams: Record<string, string | string[] | undefined>;
};

/** 성분 상세 본문 (영역은 다음 단계에서 채운다) */
export function IngredientView({ ingredient }: IngredientViewProps) {
  return (
    <main className="flex w-full min-w-0 flex-1 flex-col px-screen pt-4">
      <h1 className="text-2xl font-bold break-keep">{ingredient.standardName}</h1>
    </main>
  );
}
