import Link from "next/link";

import { serverApi } from "@/lib/api/server";
import { markIngredients } from "@/lib/product/display";
import type { ProductIngredient } from "@/lib/product/types";
import type { IngredientPreferences } from "@/lib/search/types";

const PREFERENCES_PATH = "/api/users/me/ingredient-preferences";

/** 내 선호·기피 성분. 비회원·로그인 만료면 null (서버에서 불러와 비회원이 로그인 만료 처리로 끌려가지 않게 한다) */
async function loadPreferences(): Promise<IngredientPreferences | null> {
  try {
    return await serverApi.get<IngredientPreferences>(PREFERENCES_PATH);
  } catch {
    return null;
  }
}

/** 로그인했으면 내 선호·기피 표시를 붙여 그린다. 불러오는 동안은 표시 없는 목록을 보여준다 */
export async function IngredientListWithPreferences({ ingredients }: { ingredients: ProductIngredient[] }) {
  return <IngredientList ingredients={ingredients} preferences={await loadPreferences()} />;
}

type IngredientListProps = { ingredients: ProductIngredient[]; preferences: IngredientPreferences | null };

/**
 * 전성분 (FR-PRD-02). 제품에 표기된 순서대로 보여준다.
 * - 표준 성분에 연결된 성분은 성분 상세 링크, 아직 확인되지 않은 성분은 표기 그대로 흐리게
 * - 내 기피 성분은 빨강, 선호 성분은 핑크로 강조하고 맨 위에 개수를 알려준다 (기획서 5.3: 숨기지 않음)
 */
export function IngredientList({ ingredients, preferences }: IngredientListProps) {
  const { items, preferredCount, avoidedCount } = markIngredients(ingredients, preferences);
  return (
    <section aria-labelledby="ingredients" className="mt-8">
      <div className="flex items-baseline justify-between">
        <h2 id="ingredients" className="text-lg font-bold">
          전성분
        </h2>
        {items.length > 0 && <span className="text-sm text-muted">{items.length}개 · 표시 순서대로</span>}
      </div>

      {(avoidedCount > 0 || preferredCount > 0) && (
        <p className="mt-2 flex flex-wrap gap-x-3 gap-y-1 text-sm">
          {avoidedCount > 0 && (
            <span className="font-bold text-badge-avoid">기피 성분 {avoidedCount}개가 들어 있어요</span>
          )}
          {preferredCount > 0 && (
            <span className="font-bold text-brand-dark">선호 성분 {preferredCount}개가 들어 있어요</span>
          )}
        </p>
      )}

      {items.length === 0 ? (
        <p className="mt-3 rounded-md bg-surface-muted px-4 py-4 text-sm text-muted">전성분 정보가 아직 없어요.</p>
      ) : (
        <ol className="mt-3 flex flex-wrap gap-1.5">
          {items.map((item) => {
            const tone =
              item.preference === "AVOIDED"
                ? "border-badge-avoid bg-badge-avoid-bg text-badge-avoid font-bold"
                : item.preference === "PREFERRED"
                  ? "border-brand bg-brand-light text-brand-dark font-bold"
                  : "border-line bg-surface text-ink";
            const label =
              item.preference === "AVOIDED" ? ", 기피 성분" : item.preference === "PREFERRED" ? ", 선호 성분" : "";
            return (
              <li key={item.order}>
                {item.ingredientId === null ? (
                  <span
                    title="아직 확인되지 않은 성분이에요"
                    className="inline-flex min-h-9 max-w-full items-center rounded-[18px] py-1 [overflow-wrap:anywhere] border border-dashed border-line-strong px-3 text-sm text-muted"
                  >
                    {item.rawName}
                    <span className="sr-only">, 확인되지 않은 성분</span>
                  </span>
                ) : (
                  <Link
                    href={`/ingredients/${item.ingredientId}`}
                    className={`inline-flex min-h-9 max-w-full items-center rounded-[18px] py-1 [overflow-wrap:anywhere] border px-3 text-sm hover:border-line-strong focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand ${tone}`}
                  >
                    {item.rawName}
                    <span className="sr-only">{label}</span>
                  </Link>
                )}
              </li>
            );
          })}
        </ol>
      )}
    </section>
  );
}
