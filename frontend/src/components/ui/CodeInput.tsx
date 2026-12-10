"use client";

import { useId, useState, type InputHTMLAttributes, type ReactNode, type Ref } from "react";

type CodeInputProps = Omit<
  InputHTMLAttributes<HTMLInputElement>,
  "id" | "value" | "onChange" | "maxLength" | "type" | "children"
> & {
  label: string;
  /** 칸 수 (= 코드 자리수) */
  length: number;
  value: string;
  /** 숫자만 남기고 length자리로 자른 값을 넘긴다 */
  onChange: (value: string) => void;
  error?: string;
  /** 오류가 없을 때 칸 아래에 보여줄 내용 (예: 남은 시간) */
  hint?: ReactNode;
  ref?: Ref<HTMLInputElement>;
};

/**
 * 숫자 인증 코드를 칸마다 한 자리씩 보여주는 입력란.
 *
 * 실제 입력은 칸 위에 투명하게 덮은 입력란 하나가 받는다. 그래서 붙여넣기, 문자·메일 코드 자동 완성
 * (autocomplete="one-time-code"), 지우기, 스크린 리더가 일반 입력란과 똑같이 동작한다.
 */
export function CodeInput({ label, length, value, onChange, error, hint, className = "", ref, ...inputProps }: CodeInputProps) {
  const id = useId();
  const messageId = `${id}-message`;
  const [focused, setFocused] = useState(false);
  const message = error ?? hint;
  // 다음에 채울 칸 (다 채웠으면 마지막 칸)
  const activeIndex = Math.min(value.length, length - 1);

  return (
    <div className={`flex flex-col gap-1.5 ${className}`}>
      <label htmlFor={id} className="text-sm font-medium text-ink">
        {label}
      </label>
      <div className="relative">
        <div aria-hidden className="flex gap-2">
          {Array.from({ length }, (_, i) => {
            const active = focused && i === activeIndex;
            return (
              <div
                key={i}
                className={`flex h-14 min-w-0 flex-1 items-center justify-center rounded-md border bg-surface font-display text-2xl font-bold text-ink transition-colors ${
                  error
                    ? "border-danger"
                    : active
                      ? "border-brand ring-2 ring-brand/20"
                      : value[i]
                        ? "border-ink/40"
                        : "border-line-strong"
                }`}
              >
                {value[i] ?? (active ? <span className="h-6 w-px animate-pulse bg-brand" /> : "")}
              </div>
            );
          })}
        </div>
        <input
          ref={ref}
          id={id}
          type="text"
          inputMode="numeric"
          pattern="[0-9]*"
          autoComplete="one-time-code"
          maxLength={length}
          value={value}
          onChange={(e) => onChange(e.target.value.replace(/\D/g, "").slice(0, length))}
          onFocus={() => setFocused(true)}
          onBlur={() => setFocused(false)}
          aria-invalid={error ? true : undefined}
          aria-describedby={message ? messageId : undefined}
          // 글자·커서는 숨기고 칸이 대신 보여준다. 끝에 커서를 고정해 중간 칸을 고칠 때 순서가 꼬이지 않게 한다
          onSelect={(e) => {
            const el = e.currentTarget;
            const end = el.value.length;
            if (el.selectionStart !== end || el.selectionEnd !== end) el.setSelectionRange(end, end);
          }}
          className="absolute inset-0 h-full w-full cursor-text bg-transparent text-transparent caret-transparent opacity-0 outline-none selection:bg-transparent"
          {...inputProps}
        />
      </div>
      {message && (
        <div id={messageId} className={`text-xs ${error ? "text-danger" : "text-muted"}`}>
          {message}
        </div>
      )}
    </div>
  );
}
