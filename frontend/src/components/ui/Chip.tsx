import type { ButtonHTMLAttributes, ReactNode } from "react";

type ChipProps = Omit<ButtonHTMLAttributes<HTMLButtonElement>, "children"> & {
  /** 선택된 칩 (카테고리 필터 등). aria-pressed로 스크린 리더에도 알린다 */
  selected?: boolean;
  children: ReactNode;
};

/**
 * 선택 칩 (카테고리 필터, 최근 검색어, 피부 고민 선택 등).
 * selected를 넘기면 켜고 끄는 버튼(aria-pressed)이 된다. 누를 수 있는 높이는 44px를 지킨다.
 */
export function Chip({ selected, className = "", type = "button", children, ...props }: ChipProps) {
  return (
    <button
      type={type}
      aria-pressed={selected}
      className={`inline-flex min-h-11 shrink-0 items-center gap-1.5 rounded-full border px-3.5 text-sm transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand disabled:cursor-not-allowed disabled:opacity-50 ${
        selected
          ? "border-brand bg-brand-light font-medium text-brand-dark"
          : "border-line-strong bg-surface text-ink hover:bg-surface-muted"
      } ${className}`}
      {...props}
    >
      {children}
    </button>
  );
}
