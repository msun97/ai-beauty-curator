import { ConcernField } from "@/components/profile/ProfileFields";

import type { StepProps } from "../OnboardingFlow";
import { StepHeading } from "./StepHeading";

/** 2단계: 피부 고민 (최대 3개, 건너뛸 수 있음). 고민 설명은 칩의 title로 보여준다 */
export function ConcernStep({ draft, updateDraft, options }: StepProps) {
  const max = options.limits.maxConcerns;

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
      <div className="mt-6">
        <ConcernField draft={draft} updateDraft={updateDraft} options={options} />
      </div>
    </section>
  );
}
