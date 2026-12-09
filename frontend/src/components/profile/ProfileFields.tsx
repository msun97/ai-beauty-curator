import { useState } from "react";

import { Chip } from "@/components/ui/Chip";
import { Icon } from "@/components/ui/Icon";
import {
  BUDGET_PRESETS,
  applyBudgetPreset,
  budgetLabel,
  selectedBudgetPreset,
  toggleWithLimit,
  type OnboardingDraft,
} from "@/lib/profile/onboardingDraft";
import type { SkinProfileOptions } from "@/lib/profile/types";

/**
 * 피부 프로필 입력 항목 (FR-PRF-01, 04). 온보딩(단계형)과 프로필 수정(한 화면)이 같은 입력 부분을 쓴다.
 * 제목과 안내 문구는 각 화면이 붙인다.
 */
export type ProfileFieldProps = {
  draft: OnboardingDraft;
  updateDraft: (update: (draft: OnboardingDraft) => OnboardingDraft) => void;
  options: SkinProfileOptions;
};

/** 피부 타입(하나)과 민감성. 설명은 선택지 API의 문구를 그대로 쓴다 */
export function SkinTypeField({ draft, updateDraft, options }: ProfileFieldProps) {
  return (
    <>
      <fieldset>
        <legend className="sr-only">피부 타입</legend>
        <div className="grid grid-cols-2 gap-3">
          {options.skinTypes.map((type) => {
            const checked = draft.skinType === type.code;
            return (
              <label
                key={type.code}
                className={`relative flex min-h-24 cursor-pointer flex-col rounded-card border p-4 transition-colors has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-brand ${
                  checked ? "border-brand bg-brand-light" : "border-line-strong bg-surface hover:bg-surface-muted"
                }`}
              >
                <input
                  type="radio"
                  name="skinType"
                  value={type.code}
                  checked={checked}
                  onChange={() => updateDraft((d) => ({ ...d, skinType: type.code }))}
                  className="sr-only"
                />
                <span className={`text-base font-bold ${checked ? "text-brand-dark" : "text-ink"}`}>{type.name}</span>
                {/* 선택된 카드의 분홍 배경(brand-light) 위에서는 보조 글자색 대비가 4.47이라 본문색으로 (NFR-UX-03) */}
                <span className={`mt-1 text-xs leading-relaxed ${checked ? "text-ink" : "text-muted"}`}>
                  {type.description}
                </span>
                {checked && (
                  <span className="absolute top-3 right-3 inline-flex size-5 items-center justify-center rounded-full bg-brand text-white">
                    <Icon name="tick" size={13} strokeWidth={2.6} />
                  </span>
                )}
              </label>
            );
          })}
        </div>
      </fieldset>

      <label className="mt-4 flex min-h-16 cursor-pointer items-center gap-3 rounded-card border border-line-strong p-4 has-[:checked]:border-brand has-[:checked]:bg-brand-light has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-brand">
        <span className="relative inline-flex size-5 shrink-0">
          <input
            type="checkbox"
            checked={draft.sensitive}
            onChange={(e) => {
              const sensitive = e.target.checked;
              updateDraft((d) => ({ ...d, sensitive }));
            }}
            className="peer size-5 cursor-pointer appearance-none rounded-xs border border-line-strong bg-surface checked:border-brand checked:bg-brand"
          />
          <Icon
            name="tick"
            size={14}
            strokeWidth={2.6}
            className="pointer-events-none absolute top-[3px] left-[3px] text-white opacity-0 peer-checked:opacity-100"
          />
        </span>
        <span>
          <strong className="block text-base">민감한 편이에요</strong>
          <span className="mt-0.5 block text-xs text-muted">{options.sensitivity.description}</span>
        </span>
      </label>
    </>
  );
}

/** 피부 고민 (최대 개수까지). 넘게 고르면 안내하고, 고른 개수를 보여준다 */
export function ConcernField({ draft, updateDraft, options }: ProfileFieldProps) {
  const max = options.limits.maxConcerns;
  const [limitNotice, setLimitNotice] = useState(false);

  function toggle(code: string) {
    const { list, limitReached } = toggleWithLimit(draft.concerns, code, max);
    setLimitNotice(limitReached);
    if (!limitReached) updateDraft((d) => ({ ...d, concerns: list }));
  }

  return (
    <>
      <div role="group" aria-label="피부 고민" className="flex flex-wrap gap-2">
        {options.concerns.map((concern) => (
          <Chip
            key={concern.code}
            selected={draft.concerns.includes(concern.code)}
            onClick={() => toggle(concern.code)}
            title={concern.description}
            className="px-4 text-base"
          >
            {concern.name}
          </Chip>
        ))}
      </div>
      <p aria-live="polite" className={`mt-4 text-sm ${limitNotice ? "text-danger" : "text-muted"}`}>
        {limitNotice
          ? `피부 고민은 ${max}개까지 고를 수 있어요. 다른 고민을 빼고 골라 주세요.`
          : `${draft.concerns.length} / ${max} 선택했어요`}
      </p>
    </>
  );
}

/**
 * 예산 구간 (하나). 한 번 눌러 고른다.
 * 저장된 값이 어느 구간과도 맞지 않으면(다른 경로로 저장된 값) 지금 값을 알려주고, 칩을 누르면 그 구간으로 바뀐다.
 */
export function BudgetField({ draft, updateDraft }: Omit<ProfileFieldProps, "options">) {
  const budget = selectedBudgetPreset(draft);
  return (
    <>
      {budget === null && (
        <p className="mb-3 text-sm text-muted">
          지금 예산: <strong className="font-medium text-ink">{budgetLabel(draft)}</strong>
        </p>
      )}
      <div role="radiogroup" aria-label="예산" className="flex flex-wrap gap-2">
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
    </>
  );
}

/** 관심 카테고리 (여러 개) */
export function CategoryField({ draft, updateDraft, options }: ProfileFieldProps) {
  function toggle(code: string) {
    updateDraft((d) => ({
      ...d,
      interestCategories: d.interestCategories.includes(code)
        ? d.interestCategories.filter((c) => c !== code)
        : [...d.interestCategories, code],
    }));
  }

  return (
    <div role="group" aria-label="관심 카테고리" className="flex flex-wrap gap-2">
      {options.categories.map((category) => (
        <Chip
          key={category.code}
          selected={draft.interestCategories.includes(category.code)}
          onClick={() => toggle(category.code)}
          className="px-4 text-base"
        >
          {category.name}
        </Chip>
      ))}
    </div>
  );
}
