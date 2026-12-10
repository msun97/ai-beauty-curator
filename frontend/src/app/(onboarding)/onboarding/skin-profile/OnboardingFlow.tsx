"use client";

import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useCallback, useEffect, useRef, useState } from "react";

import { SkinConsentCard } from "@/components/auth/SkinConsentCard";
import type { ProfileFieldProps } from "@/components/profile/ProfileFields";
import { Button } from "@/components/ui/Button";
import { FormAlert } from "@/components/ui/FormAlert";
import { Icon } from "@/components/ui/Icon";
import { ApiError } from "@/lib/api/client";
import { toast } from "@/lib/toast";
import { clearPendingProfile, readPendingProfile, writePendingProfile } from "@/lib/profile/pendingProfile";
import { clearOnboardingDraft, readOnboardingDraft, writeOnboardingDraft } from "@/lib/profile/draftStorage";
import {
  EMPTY_DRAFT,
  ONBOARDING_STEPS,
  canProceed,
  firstIncompleteStep,
  fromProfile,
  parseStep,
  stepOfField,
  type OnboardingDraft,
  type OnboardingStep,
} from "@/lib/profile/onboardingDraft";
import { profileApi } from "@/lib/profile/profileApi";
import { saveOnboarding } from "@/lib/profile/saveOnboarding";
import type { SkinProfileOptions } from "@/lib/profile/types";
import { useResetAfterLeave } from "@/lib/form/useResetAfterLeave";

import { AvoidedIngredientStep } from "./steps/AvoidedIngredientStep";
import { BudgetCategoryStep } from "./steps/BudgetCategoryStep";
import { ConcernStep } from "./steps/ConcernStep";
import { SkinTypeStep } from "./steps/SkinTypeStep";

type OnboardingFlowProps = {
  options: SkinProfileOptions;
  loggedIn: boolean;
  /** 저장 후 갈 화면 (검증된 내부 경로) */
  nextPath: string;
};

/**
 * 피부 프로필 온보딩의 단계 틀 (FR-PRF-01).
 * - 현재 단계는 주소(?step=)에 둔다. 휴대폰의 뒤로 가기가 이전 단계로 돌아가게 하기 위해서다.
 * - 입력값은 이 탭의 sessionStorage에 바로바로 남겨 새로고침해도 사라지지 않게 한다.
 * - 피부 타입만 필수이고, 나머지 단계는 비워 두고 넘어갈 수 있다.
 */
export function OnboardingFlow({ options, loggedIn, nextPath }: OnboardingFlowProps) {
  const router = useRouter();
  const pathname = usePathname();
  const searchParams = useSearchParams();
  const step = parseStep(searchParams.get("step"));

  const [draft, setDraft] = useState<OnboardingDraft>(EMPTY_DRAFT);
  const [restored, setRestored] = useState(false);
  const [saving, setSaving] = useState(false);
  /** 저장 실패: 입력 오류는 해당 단계에서 문구로, 동의 철회 상태면 동의 카드로 보여준다 */
  const [saveError, setSaveError] = useState<SaveError | null>(null);
  // 저장 후 다시 왔을 때 "저장하는 중" 상태가 남지 않게 한다
  const markCompleted = useResetAfterLeave(() => {
    setSaving(false);
    setSaveError(null);
  });
  /** 회원이 원래 등록해 둔 기피 성분 id. 저장할 때 새로 추가한 것만 등록하고 뺀 것은 지운다 */
  const existingAvoided = useRef<number[]>([]);
  /** 이 화면 안에서 "다음"으로 쌓은 기록 수. 0이면 뒤로 가기를 기록 대신 주소 교체로 처리한다 */
  const pushedSteps = useRef(0);

  // 입력값 되살리기. 저장소는 브라우저에만 있어, 서버 렌더링과 어긋나지 않게 화면이 붙은 뒤에 읽는다.
  // - 이 탭에서 입력하던 값이 있으면 그 값
  // - 없고 회원이면, 가입 직후 저장에 실패해 남은 비회원 때 입력값(FR-PRF-05)
  // - 그것도 없으면 이미 저장한 프로필과 기피 성분 (다시 들어온 회원)
  useEffect(() => {
    let cancelled = false;
    const saved = readOnboardingDraft();
    if (!loggedIn) {
      // eslint-disable-next-line react-hooks/set-state-in-effect -- 저장소 값으로 한 번 되살린다
      if (saved) setDraft(saved);
      setRestored(true);
      return;
    }
    const pending = readPendingProfile();
    Promise.all([profileApi.get(), profileApi.preferences()])
      .then(([profile, preferences]) => {
        if (cancelled) return;
        const avoided = preferences.avoided.items.map((i) => ({ id: i.ingredientId, name: i.standardName }));
        existingAvoided.current = avoided.map((i) => i.id);
        if (saved) setDraft(saved);
        else if (pending) setDraft(pending);
        else if (profile) setDraft(fromProfile(profile, avoided));
        else setDraft({ ...EMPTY_DRAFT, avoided });
      })
      .catch(() => {
        // 불러오지 못해도 새로 입력할 수 있게 한다 (저장 시 기피 성분은 다시 등록해도 결과가 같음).
        // 다만 빈 칸으로 시작하면 저장한 프로필을 모르고 덮어쓸 수 있어 알린다
        if (cancelled) return;
        if (saved ?? pending) setDraft((saved ?? pending)!);
        else toast.error("저장된 피부 프로필을 불러오지 못했어요. 지금 저장하면 새로 입력한 내용으로 바뀌어요.");
      })
      .finally(() => {
        if (!cancelled) setRestored(true);
      });
    return () => {
      cancelled = true;
    };
  }, [loggedIn]);

  const updateDraft = useCallback((update: (draft: OnboardingDraft) => OnboardingDraft) => {
    setDraft((current) => {
      const next = update(current);
      writeOnboardingDraft(next);
      return next;
    });
  }, []);

  const stepHref = useCallback(
    (target: OnboardingStep) => {
      const params = new URLSearchParams(searchParams);
      if (target === 1) params.delete("step");
      else params.set("step", String(target));
      const query = params.toString();
      return query ? `${pathname}?${query}` : pathname;
    },
    [pathname, searchParams],
  );

  // 앞 단계(피부 타입)를 건너뛰고 주소로 바로 들어오면 그 단계로 돌려보낸다
  useEffect(() => {
    if (!restored) return;
    const incomplete = firstIncompleteStep(draft);
    if (incomplete !== null && step > incomplete) {
      router.replace(stepHref(incomplete), { scroll: false });
    }
  }, [restored, draft, step, router, stepHref]);

  // 단계가 바뀌면 화면 맨 위의 질문부터 보이게 하고, 질문 제목으로 초점을 옮긴다 (처음 들어올 때는 제외)
  const firstRender = useRef(true);
  useEffect(() => {
    window.scrollTo({ top: 0 });
    if (firstRender.current) {
      firstRender.current = false;
      return;
    }
    document.querySelector<HTMLElement>("[data-step-heading]")?.focus({ preventScroll: true });
  }, [step]);

  function goBack() {
    if (step === 1) {
      if (window.history.length > 1) router.back();
      else router.replace("/");
      return;
    }
    if (pushedSteps.current > 0) {
      pushedSteps.current -= 1;
      router.back();
    } else {
      router.replace(stepHref((step - 1) as OnboardingStep), { scroll: false });
    }
  }

  function goNext() {
    if (!canProceed(step, draft)) return;
    if (step < ONBOARDING_STEPS) {
      pushedSteps.current += 1;
      router.push(stepHref((step + 1) as OnboardingStep), { scroll: false });
      return;
    }
    finish();
  }

  /**
   * 마지막 단계.
   * - 회원: 바로 저장하고 원래 가려던 화면으로
   * - 비회원: 입력값을 브라우저에 보관하고 회원가입으로. 가입하면 보관한 프로필을 저장한다 (FR-PRF-05)
   */
  async function finish() {
    if (!loggedIn) {
      writePendingProfile(draft);
      clearOnboardingDraft();
      router.push(`/signup?next=${encodeURIComponent(nextPath)}`);
      return;
    }
    setSaving(true);
    setSaveError(null);
    try {
      const { failedAvoided, failedRemovals } = await saveOnboarding(draft, profileApi, existingAvoided.current);
      clearOnboardingDraft();
      clearPendingProfile();
      if (failedAvoided.length > 0) {
        toast.error(
          `기피 성분 ${failedAvoided.map((i) => i.name).join(", ")}을(를) 등록하지 못했어요. 마이에서 다시 추가해 주세요.`,
        );
      } else if (failedRemovals.length > 0) {
        toast.error("뺀 기피 성분 중 일부를 지우지 못했어요. 마이에서 다시 확인해 주세요.");
      } else {
        toast.success("피부 프로필을 저장했어요.");
      }
      markCompleted();
      router.replace(nextPath);
    } catch (e) {
      setSaving(false);
      handleSaveError(e);
    }
  }

  function handleSaveError(e: unknown) {
    if (!(e instanceof ApiError)) {
      toast.error(e);
      return;
    }
    if (e.code === SKIN_DATA_CONSENT_REQUIRED) {
      setSaveError({ kind: "consent" });
      return;
    }
    const fieldError = e.fieldErrors.find((f) => stepOfField(f.field) !== null);
    if (fieldError) {
      const target = stepOfField(fieldError.field)!;
      setSaveError({ kind: "field", step: target, message: fieldError.message });
      if (target !== step) router.replace(stepHref(target), { scroll: false });
      return;
    }
    // 세션 만료(401)는 SessionExpiryHandler가 로그인 화면으로 보낸다
    if (e.status !== 401) toast.error(e);
  }

  /** "나중에": 입력한 값은 이 탭에 남겨 두고 원래 가려던 화면으로 */
  function skip() {
    router.replace(loggedIn ? nextPath : "/");
  }

  const isLast = step === ONBOARDING_STEPS;

  return (
    <>
      <header className="relative flex h-14 items-center justify-between px-screen">
        <button
          type="button"
          onClick={goBack}
          aria-label={step === 1 ? "뒤로 가기" : "이전 단계"}
          className="-ml-2 inline-flex size-11 items-center justify-center rounded-md text-ink transition-colors hover:bg-surface-muted focus-visible:outline-2 focus-visible:outline-brand"
        >
          <Icon name="chevronLeft" size={24} />
        </button>
        <span className="absolute left-1/2 -translate-x-1/2 text-base font-bold">피부 프로필</span>
        <button
          type="button"
          onClick={skip}
          className="-mr-2 inline-flex min-h-11 items-center rounded-md px-2 text-sm text-muted hover:text-ink focus-visible:outline-2 focus-visible:outline-brand"
        >
          나중에
        </button>
      </header>

      <main className="flex flex-1 flex-col px-screen pt-2 pb-32">
        <Progress step={step} />
        {saveError?.kind === "field" && saveError.step === step && (
          <div className="mt-6">
            <FormAlert message={saveError.message} />
          </div>
        )}
        {saveError?.kind === "consent" && (
          <div className="mt-6 flex flex-col gap-2">
            <FormAlert message="피부 정보 수집·이용에 동의해야 프로필을 저장할 수 있어요. 동의한 뒤 다시 저장해 주세요." />
            <SkinConsentCard initial={{ agreed: false, agreedAt: null }} />
          </div>
        )}
        <div className="mt-8">
          <StepBody step={step} draft={draft} updateDraft={updateDraft} options={options} />
        </div>
      </main>

      <div
        data-action-bar
        className="fixed inset-x-0 bottom-0 z-10 mx-auto w-full max-w-app bg-surface/95 px-screen pt-3 pb-[calc(env(safe-area-inset-bottom)+16px)] backdrop-blur"
      >
        <Button
          className="w-full"
          onClick={goNext}
          loading={saving}
          disabled={!restored || !canProceed(step, draft)}
        >
          {isLast ? (loggedIn ? "추천 시작하기" : "가입하고 저장하기") : "다음"}
          <Icon name="chevronRight" size={19} />
        </Button>
      </div>
    </>
  );
}

const SKIN_DATA_CONSENT_REQUIRED = "SKIN_DATA_CONSENT_REQUIRED";

type SaveError = { kind: "consent" } | { kind: "field"; step: OnboardingStep; message: string };

function Progress({ step }: { step: OnboardingStep }) {
  return (
    <div className="flex items-center gap-3">
      <span className="shrink-0 text-sm text-muted">
        <b className="text-ink">{step}</b> / {ONBOARDING_STEPS}
      </span>
      <div
        role="progressbar"
        aria-label="피부 프로필 입력 진행"
        aria-valuemin={1}
        aria-valuemax={ONBOARDING_STEPS}
        aria-valuenow={step}
        className="h-1.5 flex-1 overflow-hidden rounded-full bg-surface-muted"
      >
        <div
          className="h-full rounded-full bg-brand transition-[width] motion-reduce:transition-none"
          style={{ width: `${(step / ONBOARDING_STEPS) * 100}%` }}
        />
      </div>
    </div>
  );
}

export type StepProps = ProfileFieldProps;

function StepBody({ step, ...props }: StepProps & { step: OnboardingStep }) {
  switch (step) {
    case 1:
      return <SkinTypeStep {...props} />;
    case 2:
      return <ConcernStep {...props} />;
    case 3:
      return <AvoidedIngredientStep {...props} />;
    case 4:
      return <BudgetCategoryStep {...props} />;
  }
}
