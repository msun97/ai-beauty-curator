import { useState } from "react";

import { IngredientSearch, type IngredientResult } from "@/components/profile/IngredientSearch";
import { Icon } from "@/components/ui/Icon";
import { addAvoided } from "@/lib/profile/onboardingDraft";

import type { StepProps } from "../OnboardingFlow";
import { StepHeading } from "./StepHeading";

/**
 * 3단계: 기피 성분 (FR-PRF-02, 최대 20개, 건너뛸 수 있음).
 * 성분명이나 별칭으로 검색해 추가하면 표준 성분으로 담긴다. 실제 등록은 프로필을 저장할 때 한다.
 */
export function AvoidedIngredientStep({ draft, updateDraft, options }: StepProps) {
  const max = options.limits.maxAvoidedIngredients;
  /** 스크린 리더에 알릴 추가·빼기 결과 */
  const [announcement, setAnnouncement] = useState("");
  const [limitError, setLimitError] = useState(false);

  /** 검색 결과를 누르면 담는다. 담았으면 검색어를 비운다 */
  function add(result: IngredientResult): boolean {
    const { list, result: outcome } = addAvoided(draft.avoided, { id: result.id, name: result.standardName }, max);
    setLimitError(outcome === "limit");
    if (outcome === "limit") return false;
    updateDraft((d) => ({ ...d, avoided: list }));
    if (outcome === "added") setAnnouncement(`${result.standardName}을(를) 추가했어요.`);
    return true;
  }

  function remove(id: number, name: string) {
    updateDraft((d) => ({ ...d, avoided: d.avoided.filter((i) => i.id !== id) }));
    setLimitError(false);
    setAnnouncement(`${name}을(를) 뺐어요.`);
  }

  return (
    <section>
      <StepHeading
        number={3}
        title={
          <>
            피하고 싶은 성분이
            <br />
            있나요?
          </>
        }
        description="기피 성분이 든 제품은 추천에서 제외됩니다."
      />

      <div className="mt-6">
        <IngredientSearch
          statusOf={(id) => (draft.avoided.some((i) => i.id === id) ? { kind: "added" } : { kind: "available" })}
          onSelect={add}
        />
      </div>

      <h2 className="mt-6 text-sm font-bold text-muted">
        추가한 성분 <span className="font-normal">({draft.avoided.length} / {max})</span>
      </h2>
      {draft.avoided.length === 0 ? (
        <p className="mt-2 text-sm text-subtle">아직 추가한 성분이 없어요.</p>
      ) : (
        <ul className="mt-2 flex flex-wrap gap-2">
          {draft.avoided.map((item) => (
            <li key={item.id}>
              <span className="inline-flex min-h-11 items-center gap-1 rounded-full border border-danger/40 bg-danger-bg pr-1 pl-3.5 text-sm text-danger">
                {item.name}
                <button
                  type="button"
                  aria-label={`${item.name} 빼기`}
                  onClick={() => remove(item.id, item.name)}
                  className="inline-flex size-9 items-center justify-center rounded-full hover:bg-danger/10 focus-visible:outline-2 focus-visible:outline-danger"
                >
                  <Icon name="close" size={14} />
                </button>
              </span>
            </li>
          ))}
        </ul>
      )}
      <p aria-live="polite" className="sr-only">
        {announcement}
      </p>
      <p aria-live="polite" className="mt-2 text-sm text-danger empty:hidden">
        {limitError ? `기피 성분은 ${max}개까지 추가할 수 있어요. 다른 성분을 빼고 추가해 주세요.` : ""}
      </p>

      <div className="mt-6 flex gap-2 rounded-md bg-surface-muted px-4 py-3 text-sm text-muted">
        <Icon name="info" size={18} className="mt-0.5 shrink-0" />
        <p>
          잘 모르겠다면 건너뛰어도 괜찮아요.
          <br />
          나중에 마이에서 언제든 바꿀 수 있어요.
        </p>
      </div>
    </section>
  );
}
