"use client";

import Link from "next/link";

import type { SearchIngredient } from "@/lib/search/types";

type IngredientResultsProps = {
  query: string;
  ingredients: SearchIngredient[];
};

/** 성분 탭: 성분 목록 (별칭 안내·선호/기피 태그·메뉴는 다음 단계에서 채운다) */
export function IngredientResults({ ingredients }: IngredientResultsProps) {
  return (
    <section aria-label="성분 검색 결과" className="mt-4">
      <ul className="flex flex-col divide-y divide-line">
        {ingredients.map((ingredient) => (
          <li key={ingredient.id}>
            <Link href={`/ingredients/${ingredient.id}`} className="block py-3 text-base text-ink">
              {ingredient.standardName}
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}
