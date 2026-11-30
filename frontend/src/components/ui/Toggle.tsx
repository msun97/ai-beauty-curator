import type { ButtonHTMLAttributes, ReactNode } from "react";

type ToggleProps = Omit<ButtonHTMLAttributes<HTMLButtonElement>, "children" | "onChange"> & {
  checked: boolean;
  onChange: (checked: boolean) => void;
  children: ReactNode;
};

/**
 * 켜고 끄는 스위치 (예: "기피 성분 제외"). role="switch"와 aria-checked로 상태를 알린다.
 * 라벨까지 한 버튼이라 글자를 눌러도 바뀌고, 높이 44px를 지킨다.
 */
export function Toggle({ checked, onChange, children, className = "", ...props }: ToggleProps) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      onClick={() => onChange(!checked)}
      className={`inline-flex min-h-11 shrink-0 items-center gap-2 rounded-full px-1 text-sm text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:cursor-not-allowed disabled:opacity-50 ${className}`}
      {...props}
    >
      <span
        aria-hidden="true"
        className={`relative inline-flex h-5 w-9 shrink-0 rounded-full transition-colors ${checked ? "bg-brand" : "bg-line-strong"}`}
      >
        <span
          className={`absolute top-0.5 size-4 rounded-full bg-white shadow-sm transition-[left] motion-reduce:transition-none ${checked ? "left-[18px]" : "left-0.5"}`}
        />
      </span>
      {children}
    </button>
  );
}
