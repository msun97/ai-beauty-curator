import { useState } from "react";

import { Chip } from "@/components/ui/Chip";
import { toggleWithLimit } from "@/lib/profile/onboardingDraft";

import type { StepProps } from "../OnboardingFlow";
import { StepHeading } from "./StepHeading";

/** 2단계: 피부 고민 (최대 3개, 건너뛸 수 있음). 고민 설명은 칩의 title로 보여준다 */
export function ConcernStep({ draft, updateDraft, options }: StepProps) {
  const max = options.limits.maxConcerns;
  const [limitNotice, setLimitNotice] = useState(false);

  function toggle(code: string) {
    const { list, limitReached } = toggleWithLimit(draft.concerns, code, max);
    setLimitNotice(limitReached);
    if (!limitReached) updateDraft((d) => ({ ...d, concerns: list }));
  }

  return (
    <section>
      <StepHeading
        number={2}
        title={
          <>
            요즘 가장 신경 쓰이는
            <br />
            피부 고민은요?
          </>
        }
        description={`최대 ${max}개까지 고를 수 있어요. 없으면 건너뛰어도 괜찮아요.`}
      />
      <div role="group" aria-label="피부 고민" className="mt-6 flex flex-wrap gap-2">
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
    </section>
  );
}
