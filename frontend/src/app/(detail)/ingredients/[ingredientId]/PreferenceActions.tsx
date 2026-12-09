"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";

import { Button } from "@/components/ui/Button";
import { loginPath } from "@/lib/auth/nextPath";
import { ingredientsPath } from "@/lib/profile/paths";
import { PREFERENCE_LABEL, preferenceAddedMessage, preferenceOf } from "@/lib/search/preferences";
import { searchApi } from "@/lib/search/searchApi";
import type { PreferenceState, PreferenceType } from "@/lib/search/types";
import { toast } from "@/lib/toast";

type PreferenceActionsProps = {
  ingredientId: number;
  name: string;
  /** 내 선호·기피 성분을 불러온 결과 (서버에서) */
  state: PreferenceState;
};

/**
 * 내 선호·기피 상태와 추가 버튼 (FR-PRF-02, 03). 검색 성분 탭의 ⋯ 메뉴와 같은 동작이다.
 * - 이미 등록된 목록의 버튼은 "등록됨"으로 비활성화한다. 빼기·옮기기는 선호·기피 성분 관리 화면에서 한다.
 * - 비회원은 로그인 화면으로 보내고, 로그인 후 이 화면으로 돌아온다.
 * - 회원인데 목록을 불러오지 못했으면 그렇다고 알리고, 추가는 그대로 할 수 있게 둔다 (로그인으로 보내면 맴돈다).
 * - 서버 오류(반대쪽 목록에 있음, 개수 초과, 피부 정보 동의 철회)는 문구 그대로 알린다.
 */
export function PreferenceActions({ ingredientId, name, state }: PreferenceActionsProps) {
  const router = useRouter();
  const [preferences, setPreferences] = useState(state.kind === "member" ? state.preferences : null);
  const [saving, setSaving] = useState<PreferenceType | null>(null);
  const current = preferenceOf(preferences, ingredientId);

  async function add(type: PreferenceType) {
    if (state.kind === "guest") {
      toast.info("선호·기피 성분은 로그인하면 등록할 수 있어요.");
      router.push(loginPath(`${window.location.pathname}${window.location.search}`));
      return;
    }
    setSaving(type);
    try {
      setPreferences(await searchApi.addPreference(ingredientId, type));
      toast.success(preferenceAddedMessage(name, type));
    } catch (e) {
      toast.error(e);
    } finally {
      setSaving(null);
    }
  }

  return (
    <section aria-labelledby="my-preference" className="mt-6">
      <div className="flex items-center gap-2">
        <h2 id="my-preference" className="text-base font-bold">
          내 성분 설정
        </h2>
        {current && (
          <span
            className={`rounded-sm px-1.5 py-0.5 text-xs font-medium ${
              current === "AVOIDED" ? "bg-badge-avoid-bg text-badge-avoid" : "bg-brand-light text-brand-dark"
            }`}
          >
            {PREFERENCE_LABEL[current]}
          </span>
        )}
      </div>
      <p className="mt-1 text-sm text-muted">
        기피 성분이 든 제품은 추천에서 빠지고, 선호 성분은 궁합 점수에 반영돼요.
      </p>
      <div className="mt-3 grid grid-cols-2 gap-2">
        {(["PREFERRED", "AVOIDED"] as const).map((type) => (
          <Button
            key={type}
            variant="secondary"
            loading={saving === type}
            disabled={current === type || (saving !== null && saving !== type)}
            onClick={() => add(type)}
          >
            {current === type
              ? `${PREFERENCE_LABEL[type]}에 등록됨`
              : `${type === "PREFERRED" ? "선호" : "기피"}에 추가`}
          </Button>
        ))}
      </div>
      {state.kind === "unavailable" && !preferences && (
        <p role="note" className="mt-2 text-sm text-muted">
          내 성분 설정을 불러오지 못해 등록 여부를 표시하지 못했어요.
        </p>
      )}
      {state.kind !== "guest" && (
        <Link
          href={ingredientsPath(current === "PREFERRED" ? "preferred" : "avoided")}
          className="mt-2 inline-flex min-h-11 items-center text-sm text-muted underline underline-offset-2 hover:text-ink focus-visible:outline-2 focus-visible:outline-brand"
        >
          선호·기피 성분 관리에서 빼거나 옮길 수 있어요
        </Link>
      )}
    </section>
  );
}
