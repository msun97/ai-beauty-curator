"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, type FormEvent } from "react";

import { GoogleLogo } from "@/components/auth/GoogleLoginButton";
import { SocialLoginErrorAlert } from "@/components/auth/SocialLoginErrorAlert";

import { BottomSheet } from "@/components/ui/BottomSheet";
import { Button, buttonClassName } from "@/components/ui/Button";
import { FormAlert } from "@/components/ui/FormAlert";
import { PasswordField } from "@/components/ui/PasswordField";
import { SubmitButton } from "@/components/ui/SubmitButton";
import { Icon } from "@/components/ui/Icon";
import { clientApi } from "@/lib/api/client";
import { GOOGLE_REAUTH_URL } from "@/lib/auth/socialLogin";
import { NO_ERRORS, toFormErrors, type FormErrors } from "@/lib/form/formErrors";
import { toast } from "@/lib/toast";
import { useResetAfterLeave } from "@/lib/form/useResetAfterLeave";

/** 백엔드 요청 필드명과 같게 둔다 (서버 fieldErrors가 그대로 입력란에 붙도록) */
const FIELDS = ["password"] as const;
type Field = (typeof FIELDS)[number];

const WITHDRAWAL_API = "/api/users/me/withdrawal";
const FAREWELL = "탈퇴했어요. 그동안 pickly를 이용해 주셔서 고마워요.";

/** 본인 확인 방식: 비밀번호가 있으면 비밀번호, 없으면(구글 전용 계정) 구글 재인증 */
export function WithdrawalForm({ hasPassword }: { hasPassword: boolean }) {
  return hasPassword ? <PasswordWithdrawal /> : <GoogleWithdrawal />;
}

/**
 * 비밀번호 확인 → 최종 확인 시트 → 탈퇴.
 * - 비밀번호가 틀리면(PASSWORD_MISMATCH) 시트를 닫고 입력란에 오류를 붙인다.
 * - 성공하면 백엔드가 로그인 쿠키를 지우므로 홈으로 보내고 화면을 새로 그린다.
 */
function PasswordWithdrawal() {
  const router = useRouter();
  const [password, setPassword] = useState("");
  const [errors, setErrors] = useState<FormErrors<Field>>(NO_ERRORS);
  const [confirming, setConfirming] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  // 탈퇴 후 새 계정으로 다시 왔을 때 비밀번호·확인 시트·"처리 중" 상태가 남지 않게 한다
  const markCompleted = useResetAfterLeave(() => {
    setPassword("");
    setErrors(NO_ERRORS);
    setConfirming(false);
    setSubmitting(false);
  });
  const input = useRef<HTMLInputElement>(null);

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!password) {
      setErrors({ fields: { password: "비밀번호를 입력해 주세요." }, form: null });
      input.current?.focus();
      return;
    }
    setErrors(NO_ERRORS);
    setConfirming(true);
  }

  async function withdraw() {
    if (submitting) return;
    setSubmitting(true);
    try {
      await clientApi.post<void>(WITHDRAWAL_API, { password });
    } catch (e) {
      setErrors(toFormErrors(e, FIELDS));
      setSubmitting(false);
      setConfirming(false);
      // 시트가 닫히며 초점이 돌아온 뒤 입력란으로 옮긴다
      requestAnimationFrame(() => input.current?.focus());
      return;
    }
    toast.success(FAREWELL);
    setConfirming(false);
    markCompleted();
    router.replace("/");
    router.refresh();
  }

  return (
    <form onSubmit={handleSubmit} noValidate className="mt-6 flex flex-col gap-5">
      {errors.form && <FormAlert message={errors.form.message} traceId={errors.form.traceId} />}
      <PasswordField
        ref={input}
        label="비밀번호 확인"
        name="password"
        autoComplete="current-password"
        value={password}
        onChange={(e) => {
          setPassword(e.target.value);
          if (errors.fields.password) setErrors((p) => ({ ...p, fields: { ...p.fields, password: undefined } }));
        }}
        error={errors.fields.password}
        hint="본인 확인을 위해 지금 쓰는 비밀번호를 입력해 주세요."
      />
      <SubmitButton variant="danger" className="w-full">
        탈퇴하기
      </SubmitButton>

      <ConfirmSheet
        open={confirming}
        submitting={submitting}
        onCancel={() => setConfirming(false)}
        onConfirm={withdraw}
      />
    </form>
  );
}

/**
 * 구글 전용 계정 (FIX-010): 구글로 본인 확인 → 최종 확인 시트 → 탈퇴.
 * 구글 확인을 마치면 백엔드가 5분짜리 확인 쿠키와 함께 /my/withdraw?reauth=ok 로 돌려보낸다.
 * 확인 시간이 지나 탈퇴가 거절되면(SOCIAL_REAUTH_REQUIRED) 다시 확인하게 한다.
 */
function GoogleWithdrawal() {
  const router = useRouter();
  const [reauthed, setReauthed] = useState(false);
  const [error, setError] = useState<FormErrors<never>["form"]>(null);
  const [confirming, setConfirming] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const markCompleted = useResetAfterLeave(() => {
    setReauthed(false);
    setError(null);
    setConfirming(false);
    setSubmitting(false);
  });

  useEffect(() => {
    const url = new URL(window.location.href);
    if (url.searchParams.get("reauth") !== "ok") return;
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 주소창은 화면이 뜬 뒤에만 읽을 수 있다
    setReauthed(true);
    // 새로고침·뒤로 가기로 "확인 완료"가 다시 뜨지 않게 주소에서 지운다 (실제 확인은 서버의 쿠키로 한다)
    url.searchParams.delete("reauth");
    window.history.replaceState(window.history.state, "", `${url.pathname}${url.search}${url.hash}`);
  }, []);

  async function withdraw() {
    if (submitting) return;
    setSubmitting(true);
    try {
      await clientApi.post<void>(WITHDRAWAL_API, {});
    } catch (e) {
      const form = toFormErrors(e, []).form;
      if (form?.code === "SOCIAL_REAUTH_REQUIRED") setReauthed(false);
      setError(form);
      setSubmitting(false);
      setConfirming(false);
      return;
    }
    toast.success(FAREWELL);
    setConfirming(false);
    markCompleted();
    router.replace("/");
    router.refresh();
  }

  return (
    <div className="mt-6 flex flex-col gap-5">
      <SocialLoginErrorAlert context="reauth" />
      {error && <FormAlert message={error.message} traceId={error.traceId} />}
      {reauthed ? (
        <>
          <div role="status" className="flex items-center gap-2 rounded-md bg-surface-muted px-4 py-3 text-sm">
            <Icon name="check" size={18} className="shrink-0 text-success" />
            구글 계정으로 본인 확인을 마쳤어요. 5분 안에 탈퇴를 진행해 주세요.
          </div>
          <Button variant="danger" className="w-full" onClick={() => setConfirming(true)}>
            탈퇴하기
          </Button>
        </>
      ) : (
        <>
          <p className="text-sm text-muted">본인 확인을 위해 가입할 때 쓴 구글 계정으로 다시 인증해 주세요.</p>
          <button
            type="button"
            onClick={() => {
              window.location.href = GOOGLE_REAUTH_URL;
            }}
            className={buttonClassName("secondary", "w-full gap-2")}
          >
            <GoogleLogo />
            구글로 본인 확인
          </button>
        </>
      )}
      <ConfirmSheet
        open={confirming}
        submitting={submitting}
        onCancel={() => setConfirming(false)}
        onConfirm={withdraw}
      />
    </div>
  );
}

function ConfirmSheet({
  open,
  submitting,
  onCancel,
  onConfirm,
}: {
  open: boolean;
  submitting: boolean;
  onCancel: () => void;
  onConfirm: () => void;
}) {
  return (
    <BottomSheet
      open={open}
      onClose={onCancel}
      title="정말 탈퇴할까요?"
      footer={
        <div className="flex gap-2">
          <Button variant="secondary" className="flex-1" disabled={submitting} onClick={onCancel}>
            취소
          </Button>
          <Button variant="danger" className="flex-1" loading={submitting} onClick={onConfirm}>
            탈퇴하기
          </Button>
        </div>
      }
    >
      <p className="text-base text-ink">계정과 피부 프로필, 북마크 등 모든 정보가 바로 삭제되고 되돌릴 수 없어요.</p>
    </BottomSheet>
  );
}
