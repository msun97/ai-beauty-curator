import { useId, type ReactNode, type SelectHTMLAttributes, type TextareaHTMLAttributes } from "react";

/** 관리자 화면 제목줄: 제목·설명과 오른쪽 동작 버튼 */
export function AdminPageHeader({ title, description, actions }: { title: string; description?: string; actions?: ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
      <div>
        <h1 className="text-2xl font-bold text-balance text-ink-strong">{title}</h1>
        {description && <p className="mt-1 text-sm text-pretty text-muted">{description}</p>}
      </div>
      {actions && <div className="flex items-center gap-2">{actions}</div>}
    </div>
  );
}

/** 흰 카드 영역 */
export function AdminCard({ title, description, children, className = "" }: { title?: string; description?: string; children: ReactNode; className?: string }) {
  return (
    <section className={`rounded-card border border-line bg-surface p-6 ${className}`}>
      {title && <h2 className="text-lg font-bold text-balance text-ink-strong">{title}</h2>}
      {description && <p className="mt-1 text-sm text-pretty text-muted">{description}</p>}
      <div className={title || description ? "mt-4" : ""}>{children}</div>
    </section>
  );
}

type FieldShellProps = { label: string; hint?: string; error?: string; required?: boolean };

/** 여러 줄 입력. TextField와 같은 모양·오류 연결(aria-invalid, aria-describedby) */
export function TextAreaField({ label, hint, error, required, className = "", ...props }: FieldShellProps & Omit<TextareaHTMLAttributes<HTMLTextAreaElement>, "id">) {
  const id = useId();
  const messageId = `${id}-message`;
  const message = error ?? hint;
  return (
    <div className={`flex flex-col gap-1.5 ${className}`}>
      <label htmlFor={id} className="text-sm font-medium text-ink">
        {label}
        {required && <span className="ml-1 text-brand">*</span>}
      </label>
      <textarea
        id={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={message ? messageId : undefined}
        className={`min-h-28 w-full rounded-md border bg-surface px-4 py-3 text-input text-ink placeholder:text-muted focus:ring-2 focus:outline-none ${
          error ? "border-danger focus:ring-danger/25" : "border-line-strong focus:border-brand focus:ring-brand/20"
        }`}
        {...props}
      />
      {message && (
        <p id={messageId} className={`text-xs text-pretty ${error ? "text-danger" : "text-muted"}`}>
          {message}
        </p>
      )}
    </div>
  );
}

/** 선택 상자. 브라우저 기본 select를 써서 키보드·스크린 리더 동작을 그대로 둔다 */
export function SelectField({ label, hint, error, required, className = "", children, ...props }: FieldShellProps & Omit<SelectHTMLAttributes<HTMLSelectElement>, "id">) {
  const id = useId();
  const messageId = `${id}-message`;
  const message = error ?? hint;
  return (
    <div className={`flex flex-col gap-1.5 ${className}`}>
      <label htmlFor={id} className="text-sm font-medium text-ink">
        {label}
        {required && <span className="ml-1 text-brand">*</span>}
      </label>
      <select
        id={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={message ? messageId : undefined}
        className={`h-12 w-full rounded-md border bg-surface px-3 text-input text-ink focus:ring-2 focus:outline-none ${
          error ? "border-danger focus:ring-danger/25" : "border-line-strong focus:border-brand focus:ring-brand/20"
        }`}
        {...props}
      >
        {children}
      </select>
      {message && (
        <p id={messageId} className={`text-xs ${error ? "text-danger" : "text-muted"}`}>
          {message}
        </p>
      )}
    </div>
  );
}

type BadgeTone = "neutral" | "success" | "danger" | "brand";

const BADGE_TONES: Record<BadgeTone, string> = {
  neutral: "bg-surface-muted text-muted",
  success: "bg-success-bg text-success",
  danger: "bg-danger-bg text-danger",
  brand: "bg-brand-tint text-brand-dark",
};

/** 상태 표시 (노출·숨김, 수집 결과 등) */
export function Badge({ tone = "neutral", children }: { tone?: BadgeTone; children: ReactNode }) {
  return (
    <span className={`inline-flex shrink-0 items-center rounded-xs px-2 py-0.5 text-xs font-bold whitespace-nowrap ${BADGE_TONES[tone]}`}>
      {children}
    </span>
  );
}

/** 빈 목록: 안내 한 줄과 다음 동작 하나 */
export function EmptyState({ message, action }: { message: string; action?: ReactNode }) {
  return (
    <div className="flex flex-col items-center gap-3 py-12 text-center">
      <p className="text-sm text-pretty text-muted">{message}</p>
      {action}
    </div>
  );
}

/** 표 불러오는 동안의 자리 (줄 모양) */
export function TableSkeleton({ rows = 5, label }: { rows?: number; label: string }) {
  return (
    <div role="status" aria-label={label} className="flex flex-col gap-2">
      {Array.from({ length: rows }, (_, i) => (
        <div key={i} className="h-12 animate-pulse rounded-md bg-surface-muted motion-reduce:animate-none" />
      ))}
    </div>
  );
}

export function formatDateTime(value: string | null): string {
  if (!value) return "-";
  return new Intl.DateTimeFormat("ko-KR", { dateStyle: "medium", timeStyle: "short", timeZone: "Asia/Seoul" }).format(new Date(value));
}

export function formatPrice(value: number | null): string {
  return value === null ? "-" : `${value.toLocaleString("ko-KR")}원`;
}
