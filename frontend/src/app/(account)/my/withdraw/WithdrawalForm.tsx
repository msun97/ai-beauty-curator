"use client";

import { useRouter } from "next/navigation";
import { useRef, useState, type FormEvent } from "react";

import { BottomSheet } from "@/components/ui/BottomSheet";
import { Button } from "@/components/ui/Button";
import { FormAlert } from "@/components/ui/FormAlert";
import { PasswordField } from "@/components/ui/PasswordField";
import { SubmitButton } from "@/components/ui/SubmitButton";
import { clientApi } from "@/lib/api/client";
import { NO_ERRORS, toFormErrors, type FormErrors } from "@/lib/form/formErrors";
import { toast } from "@/lib/toast";
import { useResetAfterLeave } from "@/lib/form/useResetAfterLeave";

/** 백엔드 요청 필드명과 같게 둔다 (서버 fieldErrors가 그대로 입력란에 붙도록) */
const FIELDS = ["password"] as const;
type Field = (typeof FIELDS)[number];

/**
 * 비밀번호 확인 → 최종 확인 시트 → 탈퇴.
 * - 비밀번호가 틀리면(PASSWORD_MISMATCH) 시트를 닫고 입력란에 오류를 붙인다.
 * - 성공하면 백엔드가 로그인 쿠키를 지우므로 홈으로 보내고 화면을 새로 그린다.
 */
export function WithdrawalForm() {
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
      await clientApi.post<void>("/api/users/me/withdrawal", { password });
    } catch (e) {
      setErrors(toFormErrors(e, FIELDS));
      setSubmitting(false);
      setConfirming(false);
      // 시트가 닫히며 초점이 돌아온 뒤 입력란으로 옮긴다
      requestAnimationFrame(() => input.current?.focus());
      return;
    }
    toast.success("탈퇴했어요. 그동안 pickly를 이용해 주셔서 고마워요.");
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

      <BottomSheet
        open={confirming}
        onClose={() => setConfirming(false)}
        title="정말 탈퇴할까요?"
        footer={
          <div className="flex gap-2">
            <Button variant="secondary" className="flex-1" disabled={submitting} onClick={() => setConfirming(false)}>
              취소
            </Button>
            <Button variant="danger" className="flex-1" loading={submitting} onClick={withdraw}>
              탈퇴하기
            </Button>
          </div>
        }
      >
        <p className="text-base text-ink">
          계정과 피부 프로필, 북마크 등 모든 정보가 바로 삭제되고 되돌릴 수 없어요.
        </p>
      </BottomSheet>
    </form>
  );
}
