"use client";

import { useState, type ReactNode } from "react";

import { BudgetField, CategoryField, ConcernField, SkinTypeField } from "@/components/profile/ProfileFields";
import type { OnboardingDraft } from "@/lib/profile/onboardingDraft";
import { editDraftOf } from "@/lib/profile/profileEdit";
import type { SkinProfile, SkinProfileOptions } from "@/lib/profile/types";

type SkinProfileEditFormProps = {
  options: SkinProfileOptions;
  profile: SkinProfile;
  /** 등록한 기피·선호 성분 수 (불러오지 못했으면 null) */
  ingredientCounts: { avoided: number; preferred: number } | null;
};

/**
 * 피부 프로필 수정 폼 (FR-PRF-04). 섹션별로 한 화면에서 고치고 하단 버튼으로 한 번에 저장한다.
 * 입력 부분은 온보딩과 같은 컴포넌트를 쓴다 (components/profile/ProfileFields).
 */
export function SkinProfileEditForm({ options, profile, ingredientCounts }: SkinProfileEditFormProps) {
  const [draft, setDraft] = useState<OnboardingDraft>(() => editDraftOf(profile));
  const fieldProps = { draft, updateDraft: (update: (d: OnboardingDraft) => OnboardingDraft) => setDraft(update), options };

  return (
    <div className="mt-6 flex flex-col gap-10 pb-32">
      <Section id="skin-type" title="피부 타입">
        <SkinTypeField {...fieldProps} />
      </Section>
      <Section id="concerns" title="피부 고민" description={`최대 ${options.limits.maxConcerns}개까지 고를 수 있어요.`}>
        <ConcernField {...fieldProps} />
      </Section>
      <Section id="budget" title="예산" description="추천 제품의 가격대를 맞춰 드려요.">
        <BudgetField draft={draft} updateDraft={fieldProps.updateDraft} />
      </Section>
      <Section id="categories" title="관심 있는 제품 종류" description="여러 개 고를 수 있어요.">
        <CategoryField {...fieldProps} />
      </Section>
      {ingredientCounts && (
        // 기피·선호 성분은 별도 관리 화면에서 고친다 (관리 화면이 생기면 링크로 바꾼다)
        <p className="rounded-card bg-surface-muted px-5 py-4 text-sm text-muted">
          기피 성분 <strong className="text-ink">{ingredientCounts.avoided}개</strong> · 선호 성분{" "}
          <strong className="text-ink">{ingredientCounts.preferred}개</strong>를 등록했어요. 성분 상세 화면에서 바꿀 수
          있어요.
        </p>
      )}
    </div>
  );
}

function Section({
  id,
  title,
  description,
  children,
}: {
  id: string;
  title: string;
  description?: string;
  children: ReactNode;
}) {
  return (
    <section aria-labelledby={`${id}-title`} id={id} className="scroll-mt-20">
      <h2 id={`${id}-title`} className="text-lg font-bold">
        {title}
      </h2>
      {description && <p className="mt-1 text-sm text-muted">{description}</p>}
      <div className="mt-4">{children}</div>
    </section>
  );
}
