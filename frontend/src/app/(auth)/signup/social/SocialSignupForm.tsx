"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, type FormEvent } from "react";

import { GoogleLoginButton } from "@/components/auth/GoogleLoginButton";
import { LegalDocument } from "@/components/legal/LegalDocument";
import { AgreementList } from "@/components/ui/AgreementList";
import { BottomSheet } from "@/components/ui/BottomSheet";
import { Button, buttonClassName } from "@/components/ui/Button";
import { FormAlert } from "@/components/ui/FormAlert";
import { Icon } from "@/components/ui/Icon";
import { SubmitButton } from "@/components/ui/SubmitButton";
import { TextField } from "@/components/ui/TextField";
import { AGREEMENT_DOCUMENTS } from "@/content/legal";
import { clientApi } from "@/lib/api/client";
import type { AuthUser } from "@/lib/api/types";
import { isDocumentAgreement, SIGNUP_AGREEMENTS, type DocumentAgreementKey } from "@/lib/auth/agreements";
import { safeNextPath } from "@/lib/auth/nextPath";
import {
  EMPTY_SOCIAL_DETAILS,
  NICKNAME_MAX_LENGTH,
  SOCIAL_DETAIL_FIELDS,
  toSocialSignupRequest,
  validateSocialDetails,
  type SocialDetailField,
  type SocialDetailValues,
} from "@/lib/auth/signupValidation";
import { SOCIAL_SIGNUP_API } from "@/lib/auth/socialLogin";
import { mergeGuestCompareAfterLogin } from "@/lib/compare/afterLogin";
import { NO_ERRORS, firstErrorField, toFormErrors, type FieldErrors, type FormErrors } from "@/lib/form/formErrors";
import { useResetOnLeave } from "@/lib/form/useResetAfterLeave";
import { savePendingProfileAfterSignup } from "@/lib/profile/afterSignup";

/** 가입 티켓이 없거나 만료됐을 때 백엔드가 주는 코드 */
const EXPIRED_TICKET = "INVALID_SOCIAL_SIGNUP_TICKET";

type Ticket =
  | { status: "loading" }
  | { status: "ready"; email: string }
  | { status: "expired"; message: string }
  | { status: "error"; message: string; traceId: string | null };

/**
 * 구글 가입 동의 (FR-AUTH-06): 가입될 이메일을 보여주고 닉네임(선택)·약관 동의를 받는다.
 * - 가입 티켓(10분)이 없거나 만료됐으면 구글로 다시 시작하게 한다.
 * - 가입하면 백엔드가 로그인 쿠키를 준다. 이메일 가입과 같이 비회원 때의 비교 목록·피부 프로필을 옮기고 ?next=로 간다.
 */
export function SocialSignupForm() {
  const [ticket, setTicket] = useState<Ticket>({ status: "loading" });
  const [attempt, setAttempt] = useState(0);
  // 가입 후 다시 왔을 때(다른 티켓) 이전 이메일이 남지 않게 다시 불러온다
  useResetOnLeave(() => {
    setTicket({ status: "loading" });
    setAttempt((n) => n + 1);
  });

  useEffect(() => {
    let cancelled = false;
    clientApi
      .get<{ email: string }>(SOCIAL_SIGNUP_API)
      .then((res) => {
        if (!cancelled) setTicket({ status: "ready", email: res.email });
      })
      .catch((e: unknown) => {
        if (cancelled) return;
        const form = toFormErrors(e, []).form;
        if (form?.code === EXPIRED_TICKET) {
          setTicket({ status: "expired", message: form.message });
        } else {
          setTicket({
            status: "error",
            message: form?.message ?? "정보를 불러오지 못했어요.",
            traceId: form?.traceId ?? null,
          });
        }
      });
    return () => {
      cancelled = true;
    };
  }, [attempt]);

  switch (ticket.status) {
    case "loading":
      return (
        <p role="status" className="py-10 text-center text-sm text-muted">
          구글 계정 정보를 확인하고 있어요…
        </p>
      );
    case "expired":
      return <ExpiredNotice message={ticket.message} />;
    case "error":
      return (
        <div className="flex flex-col gap-4">
          <FormAlert message={ticket.message} traceId={ticket.traceId} />
          <Button
            variant="secondary"
            className="w-full"
            onClick={() => {
              setTicket({ status: "loading" });
              setAttempt((n) => n + 1);
            }}
          >
            다시 시도
          </Button>
        </div>
      );
    case "ready":
      return <DetailsForm email={ticket.email} onExpired={(message) => setTicket({ status: "expired", message })} />;
  }
}

function ExpiredNotice({ message }: { message: string }) {
  const heading = useRef<HTMLHeadingElement>(null);
  useEffect(() => {
    heading.current?.focus();
  }, []);
  return (
    <div className="flex flex-col gap-5">
      <div role="status" className="rounded-card bg-surface-muted px-5 py-6 text-center">
        <Icon name="info" size={28} className="mx-auto text-brand" />
        <h2 ref={heading} tabIndex={-1} className="mt-3 text-lg font-bold outline-none">
          구글로 다시 시작해 주세요
        </h2>
        <p className="mt-2 text-sm text-ink">{message}</p>
      </div>
      <GoogleLoginButton label="구글로 다시 시작하기" />
      <Link href="/signup" className={buttonClassName("ghost", "w-full")}>
        이메일로 가입하기
      </Link>
    </div>
  );
}

function DetailsForm({ email, onExpired }: { email: string; onExpired: (message: string) => void }) {
  const router = useRouter();
  const [values, setValues] = useState<SocialDetailValues>(EMPTY_SOCIAL_DETAILS);
  const [errors, setErrors] = useState<FormErrors<SocialDetailField>>(NO_ERRORS);
  const [submitting, setSubmitting] = useState(false);
  const inputs = useRef<Partial<Record<SocialDetailField, HTMLElement | null>>>({});
  const [viewing, setViewing] = useState<DocumentAgreementKey>("terms");
  const [sheetOpen, setSheetOpen] = useState(false);

  function update<K extends keyof SocialDetailValues>(key: K, value: SocialDetailValues[K]) {
    setValues((prev) => ({ ...prev, [key]: value }));
    if (errors.fields[key]) {
      setErrors((prev) => ({ ...prev, fields: { ...prev.fields, [key]: undefined } }));
    }
  }

  function focusFirstError(fields: FieldErrors<SocialDetailField>) {
    const field = firstErrorField(SOCIAL_DETAIL_FIELDS, fields);
    if (field) inputs.current[field]?.focus();
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) return;
    const clientErrors = validateSocialDetails(values);
    if (Object.keys(clientErrors).length > 0) {
      setErrors({ fields: clientErrors, form: null });
      focusFirstError(clientErrors);
      return;
    }
    setSubmitting(true);
    setErrors(NO_ERRORS);
    try {
      await clientApi.post<AuthUser>(SOCIAL_SIGNUP_API, toSocialSignupRequest(values));
    } catch (e) {
      const next = toFormErrors(e, SOCIAL_DETAIL_FIELDS);
      if (next.form?.code === EXPIRED_TICKET) {
        onExpired(next.form.message);
        return;
      }
      setErrors(next);
      setSubmitting(false);
      focusFirstError(next.fields);
      return;
    }
    const next = safeNextPath(new URLSearchParams(window.location.search).get("next"));
    await mergeGuestCompareAfterLogin();
    router.replace(await savePendingProfileAfterSignup(next));
    router.refresh();
  }

  const nicknameLength = values.nickname.length;

  return (
    <form onSubmit={handleSubmit} noValidate className="flex flex-col gap-5">
      {errors.form && <FormAlert message={errors.form.message} traceId={errors.form.traceId} />}

      <div className="flex items-center gap-2 rounded-md bg-surface-muted px-4 py-3 text-sm">
        <Icon name="check" size={18} className="shrink-0 text-success" />
        <span className="break-all">{email}</span>
        <span className="ml-auto shrink-0 text-xs text-success">구글 계정</span>
      </div>

      <TextField
        ref={(el) => {
          inputs.current.nickname = el;
        }}
        label="닉네임 (선택)"
        name="nickname"
        autoComplete="nickname"
        placeholder="비워 두면 이메일 앞부분으로 정해져요"
        value={values.nickname}
        onChange={(e) => update("nickname", e.target.value)}
        error={errors.fields.nickname}
        trailing={
          <span
            className={`pr-3 font-display text-xs tabular-nums ${nicknameLength > NICKNAME_MAX_LENGTH ? "text-danger" : "text-muted"}`}
          >
            {nicknameLength}/{NICKNAME_MAX_LENGTH}
            <span className="sr-only">자</span>
          </span>
        }
      />

      <div
        ref={(el) => {
          inputs.current.agreements = el;
        }}
        tabIndex={-1}
        className="outline-none"
      >
        <AgreementList
          items={SIGNUP_AGREEMENTS}
          value={values.agreements}
          onChange={(next) => update("agreements", next)}
          onView={(item) => {
            if (!isDocumentAgreement(item.key)) return;
            setViewing(item.key);
            setSheetOpen(true);
          }}
          error={errors.fields.agreements}
        />
      </div>

      <BottomSheet
        open={sheetOpen}
        onClose={() => setSheetOpen(false)}
        title={AGREEMENT_DOCUMENTS[viewing].title}
        footer={
          <Button
            className="w-full"
            onClick={() => {
              update("agreements", { ...values.agreements, [viewing]: true });
              setSheetOpen(false);
            }}
          >
            동의하고 닫기
          </Button>
        }
      >
        <LegalDocument document={AGREEMENT_DOCUMENTS[viewing]} sectionHeading="h3" />
      </BottomSheet>

      <SubmitButton loading={submitting} pendingText="가입하는 중…" className="mt-1 w-full">
        가입하기
      </SubmitButton>
    </form>
  );
}
