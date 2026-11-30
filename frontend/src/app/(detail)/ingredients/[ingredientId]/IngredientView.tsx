import { ShareButton } from "@/components/ui/ShareButton";
import { splitAliases } from "@/lib/ingredient/display";
import type { IngredientDetail } from "@/lib/ingredient/types";

import { AliasList } from "./AliasList";

type IngredientViewProps = {
  ingredient: IngredientDetail;
  searchParams: Record<string, string | string[] | undefined>;
};

/**
 * 성분 상세 본문 (FR-ING-01~03).
 * 이름 → 일반적 특성 → 내 선호·기피 → 출처 → 이 성분이 들어간 제품 순서로 보여준다.
 */
export function IngredientView({ ingredient }: IngredientViewProps) {
  return (
    <main className="flex w-full min-w-0 flex-1 flex-col px-screen pt-4">
      <IngredientName ingredient={ingredient} />
    </main>
  );
}

/** 표준명(제목), 영문(INCI)명, 다른 이름 */
function IngredientName({ ingredient }: { ingredient: IngredientDetail }) {
  const aliases = splitAliases(ingredient.aliases, [ingredient.standardName, ingredient.inciName]);
  return (
    <section aria-labelledby="ingredient-name">
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          <p className="text-sm text-muted">성분</p>
          <h1 id="ingredient-name" className="mt-0.5 text-2xl font-bold [overflow-wrap:anywhere] break-keep text-ink">
            {ingredient.standardName}
          </h1>
          {ingredient.inciName && (
            <p lang="en" className="mt-1 font-display text-sm [overflow-wrap:anywhere] text-muted">
              {ingredient.inciName}
            </p>
          )}
        </div>
        <ShareButton title={`${ingredient.standardName} 성분 정보`} />
      </div>
      <AliasList shown={aliases.shown} hidden={aliases.hidden} />
    </section>
  );
}
