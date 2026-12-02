"use client";

import { useId, useState } from "react";

import { SkinConsentCard } from "@/components/auth/SkinConsentCard";
import { IngredientSearch, type IngredientResult, type ResultStatus } from "@/components/profile/IngredientSearch";
import { BottomSheet } from "@/components/ui/BottomSheet";
import { Button } from "@/components/ui/Button";
import { FormAlert } from "@/components/ui/FormAlert";
import { Icon } from "@/components/ui/Icon";
import { ApiError } from "@/lib/api/client";
import { ingredientsPath, type IngredientTab } from "@/lib/profile/paths";
import { profileApi } from "@/lib/profile/profileApi";
import { listOf, movePreference } from "@/lib/profile/preferenceMove";
import { toast } from "@/lib/toast";
import type { IngredientPreferences, PreferenceType } from "@/lib/search/types";

type IngredientPreferenceManagerProps = { initial: IngredientPreferences; tab: IngredientTab };

const TABS: { id: IngredientTab; type: PreferenceType; label: string; notice: string }[] = [
  {
    id: "avoided",
    type: "AVOIDED",
    label: "기피 성분",
    notice: "기피 성분이 들어간 제품은 추천에서 제외되고, 트렌드에서는 배지로 알려드려요.",
  },
  {
    id: "preferred",
    type: "PREFERRED",
    label: "선호 성분",
    notice: "선호 성분이 들어간 제품은 궁합 점수에 더해져요.",
  },
];

/**
 * 선호·기피 성분 관리 (FR-PRF-02, 03).
 * 탭은 주소(?tab=)에도 남겨 새로고침·공유해도 같은 탭이 열리게 하되, 목록은 다시 불러오지 않는다.
 */
export function IngredientPreferenceManager({ initial, tab: initialTab }: IngredientPreferenceManagerProps) {
  const [tab, setTab] = useState<IngredientTab>(initialTab);
  const [preferences, setPreferences] = useState(initial);
  /** 처리 중인 성분 (같은 성분을 연달아 누르지 못하게) */
  const [busyId, setBusyId] = useState<number | null>(null);
  /** 스크린 리더에 알릴 추가·빼기 결과 */
  const [announcement, setAnnouncement] = useState("");
  /** 반대쪽 목록에 있는 성분을 눌렀을 때 옮길지 묻는 대상 */
  const [moveTarget, setMoveTarget] = useState<IngredientResult | null>(null);
  const [moving, setMoving] = useState(false);
  /** 피부 정보 동의를 철회한 상태라 등록할 수 없음 (빼기는 된다) */
  const [consentRequired, setConsentRequired] = useState(false);
  const baseId = useId();
  const current = TABS.find((t) => t.id === tab)!;
  const group = current.type === "AVOIDED" ? preferences.avoided : preferences.preferred;

  const full = group.items.length >= group.limit;

  function statusOf(ingredientId: number): ResultStatus {
    if (busyId === ingredientId) return { kind: "busy" };
    const registered = listOf(preferences, ingredientId);
    if (registered === current.type) return { kind: "added" };
    if (registered !== null) {
      return { kind: "other", label: registered === "AVOIDED" ? "기피 성분에 있음" : "선호 성분에 있음" };
    }
    return full ? { kind: "blocked" } : { kind: "available" };
  }

  /** 검색 결과를 누르면 바로 등록한다. 반대쪽 목록에 있으면 옮길지 묻는다. 등록했으면 검색어를 비운다 */
  async function add(result: IngredientResult): Promise<boolean> {
    if (busyId !== null) return false;
    if (listOf(preferences, result.id) !== null) {
      setMoveTarget(result);
      return false;
    }
    setBusyId(result.id);
    try {
      setPreferences(await profileApi.addPreference(result.id, current.type));
      setAnnouncement(`${result.standardName}을(를) ${current.label}으로 등록했어요.`);
      return true;
    } catch (e) {
      handleError(e);
      return false;
    } finally {
      setBusyId(null);
    }
  }

  async function move() {
    if (!moveTarget || moving) return;
    setMoving(true);
    try {
      setPreferences(await movePreference(profileApi, moveTarget.id, current.type));
      toast.success(`${moveTarget.standardName}을(를) ${current.label}으로 옮겼어요.`);
      setMoveTarget(null);
    } catch (e) {
      // 되돌리기까지 실패했을 수 있어 handleError가 서버 목록으로 다시 맞춘다
      handleError(e);
      setMoveTarget(null);
    } finally {
      setMoving(false);
    }
  }

  async function remove(ingredientId: number, name: string) {
    if (busyId !== null) return;
    setBusyId(ingredientId);
    try {
      setPreferences(await profileApi.removePreference(ingredientId));
      toast.success(`${name}을(를) 뺐어요.`);
    } catch (e) {
      handleError(e);
    } finally {
      setBusyId(null);
    }
  }

  /**
   * 등록·빼기·옮기기 실패 처리.
   * - 피부 정보 동의 철회: 동의 카드를 보여준다
   * - 개수 초과·반대쪽 목록 충돌 등: 서버 문구로 알린다
   * 화면 목록이 서버와 어긋났을 수 있으니(다른 기기에서 바꿈, 옮기기 되돌리기 실패) 목록을 다시 불러온다.
   */
  function handleError(e: unknown) {
    if (e instanceof ApiError && e.code === SKIN_DATA_CONSENT_REQUIRED) {
      setConsentRequired(true);
      return;
    }
    // 세션 만료(401)는 SessionExpiryHandler가 로그인 화면으로 보낸다
    if (!(e instanceof ApiError) || e.status !== 401) toast.error(e);
    profileApi.preferences().then(setPreferences, () => undefined);
  }

  function selectTab(next: IngredientTab) {
    setTab(next);
    window.history.replaceState(null, "", ingredientsPath(next));
  }

  return (
    <div className="mt-4">
      {consentRequired && (
        <div className="mb-4 flex flex-col gap-2">
          <FormAlert message="피부 정보 수집·이용에 동의해야 성분을 등록할 수 있어요. 동의한 뒤 다시 시도해 주세요." />
          <SkinConsentCard initial={{ agreed: false, agreedAt: null }} />
        </div>
      )}
      <div role="tablist" aria-label="성분 목록" className="grid grid-cols-2 border-b border-line">
        {TABS.map((t) => {
          const selected = t.id === tab;
          const count = (t.type === "AVOIDED" ? preferences.avoided : preferences.preferred).items.length;
          return (
            <button
              key={t.id}
              type="button"
              role="tab"
              id={`${baseId}-${t.id}-tab`}
              aria-selected={selected}
              aria-controls={`${baseId}-panel`}
              onClick={() => selectTab(t.id)}
              className={`relative flex min-h-11 items-center justify-center gap-1 text-base focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brand ${
                selected
                  ? "font-bold text-ink after:absolute after:inset-x-0 after:-bottom-px after:h-0.5 after:bg-brand"
                  : "text-muted"
              }`}
            >
              {t.label}
              <span className="font-display text-sm text-brand">{count}</span>
            </button>
          );
        })}
      </div>

      <section role="tabpanel" id={`${baseId}-panel`} aria-labelledby={`${baseId}-${tab}-tab`} className="pt-5">
        <div className="flex gap-2 rounded-md bg-surface-muted px-4 py-3 text-sm text-muted">
          <Icon name="info" size={18} className="mt-0.5 shrink-0" />
          <p>{current.notice}</p>
        </div>

        <div className="mt-5">
          <IngredientSearch statusOf={statusOf} onSelect={add} />
          <p className="mt-2 px-1 text-xs text-muted">다른 이름으로 검색해도 같은 성분으로 추가돼요.</p>
          {full && (
            <p className="mt-1 px-1 text-sm text-danger">
              {current.label}은 {group.limit}개까지 등록할 수 있어요. 다른 성분을 빼고 추가해 주세요.
            </p>
          )}
        </div>

        <h2 className="mt-6 text-sm font-bold text-muted">
          등록한 {current.label}{" "}
          <span className="font-normal">
            ({group.items.length} / {group.limit})
          </span>
        </h2>
        {group.items.length === 0 ? (
          <p className="mt-2 text-sm text-subtle">아직 등록한 {current.label}이 없어요.</p>
        ) : (
          <ul className="mt-2 flex flex-wrap gap-2">
            {group.items.map((item) => (
              <li key={item.ingredientId}>
                <span
                  className={`inline-flex min-h-11 items-center gap-1 rounded-full border pr-1 pl-3.5 text-sm ${
                    current.type === "AVOIDED"
                      ? "border-danger/40 bg-danger-bg text-danger"
                      : "border-brand/40 bg-brand-light text-brand-dark"
                  }`}
                >
                  {item.standardName}
                  <button
                    type="button"
                    aria-label={`${item.standardName} 빼기`}
                    disabled={busyId !== null}
                    onClick={() => remove(item.ingredientId, item.standardName)}
                    className="inline-flex size-9 items-center justify-center rounded-full hover:bg-ink/5 focus-visible:outline-2 focus-visible:outline-brand disabled:opacity-50"
                  >
                    <Icon name="close" size={14} />
                  </button>
                </span>
              </li>
            ))}
          </ul>
        )}
        <p aria-live="polite" className="sr-only">
          {announcement}
        </p>
      </section>

      <BottomSheet
        open={moveTarget !== null}
        onClose={() => !moving && setMoveTarget(null)}
        title={`${current.label}으로 옮길까요?`}
        footer={
          <div className="flex gap-2">
            <Button variant="secondary" className="flex-1" disabled={moving} onClick={() => setMoveTarget(null)}>
              취소
            </Button>
            <Button className="flex-1" loading={moving} onClick={move}>
              옮기기
            </Button>
          </div>
        }
      >
        <p className="text-sm text-muted">
          <strong className="text-ink">{moveTarget?.standardName}</strong>은(는){" "}
          {current.type === "AVOIDED" ? "선호 성분" : "기피 성분"}에 등록된 성분이에요. 같은 성분을 선호와 기피에 함께
          둘 수 없어요.
        </p>
      </BottomSheet>
    </div>
  );
}

const SKIN_DATA_CONSENT_REQUIRED = "SKIN_DATA_CONSENT_REQUIRED";
