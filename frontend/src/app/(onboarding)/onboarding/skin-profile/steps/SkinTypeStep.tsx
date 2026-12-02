import { SkinTypeField } from "@/components/profile/ProfileFields";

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
      <div className="mt-6">
        <SkinTypeField draft={draft} updateDraft={updateDraft} options={options} />
      </div>
    </section>
  );
}
