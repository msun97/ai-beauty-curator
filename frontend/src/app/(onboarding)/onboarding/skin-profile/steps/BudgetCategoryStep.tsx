import { BudgetField, CategoryField } from "@/components/profile/ProfileFields";
import { budgetLabel } from "@/lib/profile/onboardingDraft";

import type { StepProps } from "../OnboardingFlow";
import { StepHeading } from "./StepHeading";

/** 4단계: 예산(구간 하나), 관심 카테고리(여러 개), 입력한 내용 요약. 모두 건너뛸 수 있다 */
export function BudgetCategoryStep({ draft, updateDraft, options }: StepProps) {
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
      <div className="mt-6">
        <BudgetField draft={draft} updateDraft={updateDraft} />
      </div>

      <h2 className="mt-8 text-base font-bold">관심 있는 제품 종류</h2>
      <p className="mt-1 text-sm text-muted">여러 개 고를 수 있어요.</p>
      <div className="mt-3">
        <CategoryField draft={draft} updateDraft={updateDraft} options={options} />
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
