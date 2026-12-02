"use client";

import { useId, useState } from "react";

import { Icon } from "@/components/ui/Icon";
import { ingredientsPath, type IngredientTab } from "@/lib/profile/paths";
import type { IngredientPreferences, PreferenceType } from "@/lib/search/types";

type IngredientPreferenceManagerProps = { initial: IngredientPreferences; tab: IngredientTab };

const TABS: { id: IngredientTab; type: PreferenceType; label: string; notice: string }[] = [
  {
    id: "avoided",
    type: "AVOIDED",
    label: "기피 성분",
    notice: "기피 성분이 들어간 제품은 추천에서 제외되고, 트렌드에서는 배지로 알려드려요.",
  },
  {
    id: "preferred",
    type: "PREFERRED",
    label: "선호 성분",
    notice: "선호 성분이 들어간 제품은 궁합 점수에 더해져요.",
  },
];

/**
 * 선호·기피 성분 관리 (FR-PRF-02, 03).
 * 탭은 주소(?tab=)에도 남겨 새로고침·공유해도 같은 탭이 열리게 하되, 목록은 다시 불러오지 않는다.
 */
export function IngredientPreferenceManager({ initial, tab: initialTab }: IngredientPreferenceManagerProps) {
  const [tab, setTab] = useState<IngredientTab>(initialTab);
  const [preferences] = useState(initial);
  const baseId = useId();
  const current = TABS.find((t) => t.id === tab)!;
  const group = current.type === "AVOIDED" ? preferences.avoided : preferences.preferred;

  function selectTab(next: IngredientTab) {
    setTab(next);
    window.history.replaceState(null, "", ingredientsPath(next));
  }

  return (
    <div className="mt-4">
      <div role="tablist" aria-label="성분 목록" className="grid grid-cols-2 border-b border-line">
        {TABS.map((t) => {
          const selected = t.id === tab;
          const count = (t.type === "AVOIDED" ? preferences.avoided : preferences.preferred).items.length;
          return (
            <button
              key={t.id}
              type="button"
              role="tab"
              id={`${baseId}-${t.id}-tab`}
              aria-selected={selected}
              aria-controls={`${baseId}-panel`}
              onClick={() => selectTab(t.id)}
              className={`relative flex min-h-11 items-center justify-center gap-1 text-base focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brand ${
                selected
                  ? "font-bold text-ink after:absolute after:inset-x-0 after:-bottom-px after:h-0.5 after:bg-brand"
                  : "text-muted"
              }`}
            >
              {t.label}
              <span className="font-display text-sm text-brand">{count}</span>
            </button>
          );
        })}
      </div>

      <section role="tabpanel" id={`${baseId}-panel`} aria-labelledby={`${baseId}-${tab}-tab`} className="pt-5">
        <div className="flex gap-2 rounded-md bg-surface-muted px-4 py-3 text-sm text-muted">
          <Icon name="info" size={18} className="mt-0.5 shrink-0" />
          <p>{current.notice}</p>
        </div>

        <h2 className="mt-6 text-sm font-bold text-muted">
          등록한 {current.label}{" "}
          <span className="font-normal">
            ({group.items.length} / {group.limit})
          </span>
        </h2>
        {group.items.length === 0 ? (
          <p className="mt-2 text-sm text-subtle">아직 등록한 {current.label}이 없어요.</p>
        ) : (
          <ul className="mt-2 flex flex-wrap gap-2">
            {group.items.map((item) => (
              <li key={item.ingredientId}>
                <span
                  className={`inline-flex min-h-11 items-center gap-1 rounded-full border pr-1 pl-3.5 text-sm ${
                    current.type === "AVOIDED"
                      ? "border-danger/40 bg-danger-bg text-danger"
                      : "border-brand/40 bg-brand-light text-brand-dark"
                  }`}
                >
                  {item.standardName}
                </span>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}
