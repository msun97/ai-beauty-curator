"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type ReactNode } from "react";

import { SkinConsentCard } from "@/components/auth/SkinConsentCard";
import { BottomSheet } from "@/components/ui/BottomSheet";
import { BudgetField, CategoryField, ConcernField, SkinTypeField } from "@/components/profile/ProfileFields";
import { Button } from "@/components/ui/Button";
import { FormAlert } from "@/components/ui/FormAlert";
import { Icon } from "@/components/ui/Icon";
import { ApiError } from "@/lib/api/client";
import { useLeaveGuard } from "@/lib/form/useLeaveGuard";
import { toRequest, type OnboardingDraft } from "@/lib/profile/onboardingDraft";
import { profileApi } from "@/lib/profile/profileApi";
import { INGREDIENTS_PATH } from "@/lib/profile/paths";
import { editDraftOf, isDirty, sectionOfField, type EditSection } from "@/lib/profile/profileEdit";
import { toast } from "@/lib/toast";
import type { SkinProfile, SkinProfileOptions } from "@/lib/profile/types";
import { useResetAfterLeave } from "@/lib/form/useResetAfterLeave";

type SkinProfileEditFormProps = {
  options: SkinProfileOptions;
  profile: SkinProfile;
  /** 등록한 기피·선호 성분 수 (불러오지 못했으면 null) */
  ingredientCounts: { avoided: number; preferred: number } | null;
};

/**
 * 피부 프로필 수정 폼 (FR-PRF-04). 섹션별로 한 화면에서 고치고 하단 버튼으로 한 번에 저장한다.
 * 입력 부분은 온보딩과 같은 컴포넌트를 쓴다 (components/profile/ProfileFields).
 */
export function SkinProfileEditForm({ options, profile, ingredientCounts }: SkinProfileEditFormProps) {
  const router = useRouter();
  const [draft, setDraft] = useState<OnboardingDraft>(() => editDraftOf(profile));
  const [saving, setSaving] = useState(false);
  /** 저장 실패: 입력 오류는 해당 섹션에, 동의 철회 상태면 동의 카드로 */
  const [saveError, setSaveError] = useState<SaveError | null>(null);
  // 저장 후 다시 왔을 때 "저장하는 중" 상태가 남지 않게 한다
  const markCompleted = useResetAfterLeave(() => {
    setSaving(false);
    setSaveError(null);
  });
  const dirty = isDirty(profile, draft);
  const leaveGuard = useLeaveGuard(dirty && !saving);

  const updateDraft = (update: (d: OnboardingDraft) => OnboardingDraft) => {
    setDraft(update);
    setSaveError(null);
  };
  const fieldProps = { draft, updateDraft, options };
  const errorOf = (section: EditSection) =>
    saveError?.kind === "field" && saveError.section === section ? saveError.message : null;

  async function save() {
    const request = toRequest(draft);
    if (!request || saving) return;
    setSaving(true);
    setSaveError(null);
    try {
      await profileApi.save(request);
      leaveGuard.disable();
      toast.success("저장했어요. 궁합은 새 프로필 기준으로 보여 드려요.");
      markCompleted();
      router.push("/my");
      router.refresh();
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
      window.scrollTo({ top: 0, behavior: "smooth" });
      return;
    }
    const fieldError = e.fieldErrors.find((f) => sectionOfField(f.field) !== null);
    if (fieldError) {
      const section = sectionOfField(fieldError.field)!;
      setSaveError({ kind: "field", section, message: fieldError.message });
      document.getElementById(section)?.scrollIntoView({ behavior: "smooth", block: "start" });
      return;
    }
    // 세션 만료(401)는 SessionExpiryHandler가 로그인 화면으로 보낸다
    if (e.status !== 401) toast.error(e);
  }

  return (
    <div className="mt-6 flex flex-col gap-10 pb-32">
      {saveError?.kind === "consent" && (
        <div className="flex flex-col gap-2">
          <FormAlert message="피부 정보 수집·이용에 동의해야 프로필을 저장할 수 있어요. 동의한 뒤 다시 저장해 주세요." />
          <SkinConsentCard initial={{ agreed: false, agreedAt: null }} />
        </div>
      )}
      <Section id="skin-type" title="피부 타입" error={errorOf("skin-type")}>
        <SkinTypeField {...fieldProps} />
      </Section>
      <Section
        id="concerns"
        title="피부 고민"
        description={`최대 ${options.limits.maxConcerns}개까지 고를 수 있어요.`}
        error={errorOf("concerns")}
      >
        <ConcernField {...fieldProps} />
      </Section>
      <Section id="budget" title="예산" description="추천 제품의 가격대를 맞춰 드려요." error={errorOf("budget")}>
        <BudgetField draft={draft} updateDraft={fieldProps.updateDraft} />
      </Section>
      <Section
        id="categories"
        title="관심 있는 제품 종류"
        description="여러 개 고를 수 있어요."
        error={errorOf("categories")}
      >
        <CategoryField {...fieldProps} />
      </Section>
      {ingredientCounts && (
        // 기피·선호 성분은 별도 관리 화면에서 고친다
        <Link
          href={INGREDIENTS_PATH}
          className="flex min-h-[64px] items-center justify-between gap-3 rounded-card bg-surface-muted px-5 py-4 text-sm text-muted hover:bg-line focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
        >
          <span>
            기피 성분 <strong className="text-ink">{ingredientCounts.avoided}개</strong> · 선호 성분{" "}
            <strong className="text-ink">{ingredientCounts.preferred}개</strong>
            <span className="mt-0.5 block text-xs">선호·기피 성분 관리</span>
          </span>
          <Icon name="chevronRight" size={18} className="shrink-0 text-subtle" />
        </Link>
      )}

      <BottomSheet
        open={leaveGuard.confirmOpen}
        onClose={leaveGuard.stay}
        title="저장하지 않고 나갈까요?"
        footer={
          <div className="flex gap-2">
            <Button variant="secondary" className="flex-1" onClick={leaveGuard.stay}>
              계속 수정
            </Button>
            <Button className="flex-1" onClick={leaveGuard.leave}>
              나가기
            </Button>
          </div>
        }
      >
        <p className="text-sm text-muted">바꾼 내용은 저장되지 않아요.</p>
      </BottomSheet>

      <div
        data-action-bar
        className="fixed inset-x-0 bottom-0 z-10 mx-auto w-full max-w-app bg-surface/95 px-screen pt-3 pb-[calc(env(safe-area-inset-bottom)+16px)] backdrop-blur"
      >
        <Button className="w-full" onClick={save} loading={saving} disabled={!dirty}>
          저장
        </Button>
      </div>
    </div>
  );
}

const SKIN_DATA_CONSENT_REQUIRED = "SKIN_DATA_CONSENT_REQUIRED";

type SaveError = { kind: "consent" } | { kind: "field"; section: EditSection; message: string };

function Section({
  id,
  title,
  description,
  error,
  children,
}: {
  id: string;
  title: string;
  description?: string;
  /** 저장 실패 시 이 섹션의 입력 오류 문구 */
  error?: string | null;
  children: ReactNode;
}) {
  return (
    <section aria-labelledby={`${id}-title`} id={id} className="scroll-mt-20">
      <h2 id={`${id}-title`} className="text-lg font-bold">
        {title}
      </h2>
      {description && <p className="mt-1 text-sm text-muted">{description}</p>}
      <div className="mt-4">{children}</div>
      {error && (
        <p role="alert" className="mt-3 text-sm text-danger">
          {error}
        </p>
      )}
    </section>
  );
}
