import { Chip } from "@/components/ui/Chip";
import { BUDGET_PRESETS, applyBudgetPreset, budgetLabel, selectedBudgetPreset } from "@/lib/profile/onboardingDraft";

import type { StepProps } from "../OnboardingFlow";
import { StepHeading } from "./StepHeading";

/** 4단계: 예산(구간 하나), 관심 카테고리(여러 개), 입력한 내용 요약. 모두 건너뛸 수 있다 */
export function BudgetCategoryStep({ draft, updateDraft, options }: StepProps) {
  const budget = selectedBudgetPreset(draft);

  function toggleCategory(code: string) {
    updateDraft((d) => ({
      ...d,
      interestCategories: d.interestCategories.includes(code)
        ? d.interestCategories.filter((c) => c !== code)
        : [...d.interestCategories, code],
    }));
  }

  return (
    <section>
      <StepHeading
        number={4}
        title={
          <>
            편하게 생각하는
            <br />
            제품 예산은요?
          </>
        }
        description="추천 제품의 가격대를 맞춰 드릴게요."
      />
      <div role="radiogroup" aria-label="예산" className="mt-6 flex flex-wrap gap-2">
        {BUDGET_PRESETS.map((preset) => (
          <Chip
            key={preset.id}
            role="radio"
            aria-checked={budget === preset.id}
            selected={budget === preset.id}
            // 예산은 하나만 고르는 라디오라 Chip의 aria-pressed 대신 aria-checked를 쓴다
            aria-pressed={undefined}
            onClick={() => updateDraft((d) => applyBudgetPreset(d, preset.id))}
            className="px-4 text-base"
          >
            {preset.label}
          </Chip>
        ))}
      </div>

      <h2 className="mt-8 text-base font-bold">관심 있는 제품 종류</h2>
      <p className="mt-1 text-sm text-muted">여러 개 고를 수 있어요.</p>
      <div role="group" aria-label="관심 카테고리" className="mt-3 flex flex-wrap gap-2">
        {options.categories.map((category) => (
          <Chip
            key={category.code}
            selected={draft.interestCategories.includes(category.code)}
            onClick={() => toggleCategory(category.code)}
            className="px-4 text-base"
          >
            {category.name}
          </Chip>
        ))}
      </div>

      <Summary draft={draft} options={options} />
    </section>
  );
}

function Summary({ draft, options }: Pick<StepProps, "draft" | "options">) {
  const nameOf = (list: { code: string; name: string }[], code: string) => list.find((i) => i.code === code)?.name;
  const skinType = draft.skinType ? nameOf(options.skinTypes, draft.skinType) : null;
  const concerns = draft.concerns.map((c) => nameOf(options.concerns, c)).filter(Boolean);
  const categories = draft.interestCategories.map((c) => nameOf(options.categories, c)).filter(Boolean);
  const rows = [
    { label: "피부 타입", value: skinType ? [skinType, draft.sensitive ? "민감" : null].filter(Boolean).join(" · ") : "-" },
    { label: "피부 고민", value: concerns.length ? concerns.join(" · ") : "없음" },
    { label: "기피 성분", value: draft.avoided.length ? `${draft.avoided.length}개` : "없음" },
    { label: "예산", value: budgetLabel(draft) },
    { label: "관심 종류", value: categories.length ? categories.join(" · ") : "전체" },
  ];
  return (
    <div className="mt-8 rounded-card bg-surface-muted px-5 py-4">
      <h2 className="text-sm font-bold">프로필 요약</h2>
      <dl className="mt-2 divide-y divide-line">
        {rows.map((row) => (
          <div key={row.label} className="flex justify-between gap-4 py-2 text-sm">
            <dt className="shrink-0 text-muted">{row.label}</dt>
            <dd className="text-right font-medium">{row.value}</dd>
          </div>
        ))}
      </dl>
    </div>
  );
}
