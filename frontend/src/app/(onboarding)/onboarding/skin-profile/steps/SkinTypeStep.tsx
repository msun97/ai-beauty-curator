import { Icon } from "@/components/ui/Icon";

import type { StepProps } from "../OnboardingFlow";
import { StepHeading } from "./StepHeading";

/** 1단계: 피부 타입(필수, 하나)과 민감성. 설명은 선택지 API의 문구를 그대로 쓴다 */
export function SkinTypeStep({ draft, updateDraft, options }: StepProps) {
  return (
    <section>
      <StepHeading
        number={1}
        title={
          <>
            피부 타입을
            <br />
            알려주세요
          </>
        }
        description="지금 상태와 가장 가까운 타입을 골라 주세요."
      />
      <fieldset className="mt-6">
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
                <span className="mt-1 text-xs leading-relaxed text-muted">{type.description}</span>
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
    </section>
  );
}
