import type { ReactNode } from "react";

/** 단계 질문 제목. 단계가 바뀌면 제목으로 초점을 옮겨 스크린 리더가 새 질문을 읽게 한다 */
export function StepHeading({ number, title, description }: { number: number; title: ReactNode; description: string }) {
  return (
    <div>
      <span className="text-sm font-bold text-brand">{String(number).padStart(2, "0")}</span>
      <h1 tabIndex={-1} data-step-heading className="mt-1 text-2xl leading-snug font-bold outline-none">
        {title}
      </h1>
      <p className="mt-2 text-sm text-muted">{description}</p>
    </div>
  );
}
