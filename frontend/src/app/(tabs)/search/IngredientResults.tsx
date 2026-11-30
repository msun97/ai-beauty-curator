"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useId, useRef, useState } from "react";

import { Icon } from "@/components/ui/Icon";
import { loginPath } from "@/lib/auth/nextPath";
import { formatCount } from "@/lib/format";
import { parseSearchParams, searchPagePath } from "@/lib/search/params";
import { searchApi } from "@/lib/search/searchApi";
import type { IngredientPreferences, PreferenceType, SearchIngredient } from "@/lib/search/types";
import { toast } from "@/lib/toast";

type IngredientResultsProps = {
  query: string;
  ingredients: SearchIngredient[];
  /** 내 선호·기피 성분. 비회원이면 null */
  preferences: IngredientPreferences | null;
};

const LABEL: Record<PreferenceType, string> = { PREFERRED: "선호 성분", AVOIDED: "기피 성분" };

function preferenceOf(preferences: IngredientPreferences | null, ingredientId: number): PreferenceType | null {
  if (!preferences) return null;
  if (preferences.preferred.items.some((i) => i.ingredientId === ingredientId)) return "PREFERRED";
  if (preferences.avoided.items.some((i) => i.ingredientId === ingredientId)) return "AVOIDED";
  return null;
}

/**
 * 성분 탭 (FR-SRC-01, FR-PRF-02·03).
 * - 표준 성분명, 별칭으로 찾았으면 "'○○'(으)로 검색한 성분이에요", 일반적 특성 한 줄, 포함 제품 수
 * - 로그인했으면 내가 등록한 성분에 "선호 성분"/"기피 성분" 태그
 * - ⋯ 메뉴에서 선호·기피에 추가. 비회원은 로그인 화면으로 보낸다. 서버 오류(반대쪽 목록에 있음, 개수 초과,
 *   피부 정보 동의 철회)는 문구 그대로 알린다. 빼기는 선호·기피 성분 관리 화면(5주차)에서 한다.
 */
export function IngredientResults({ query, ingredients, preferences: initial }: IngredientResultsProps) {
  const [preferences, setPreferences] = useState(initial);
  const [saving, setSaving] = useState<number | null>(null);

  async function add(ingredient: SearchIngredient, type: PreferenceType) {
    setSaving(ingredient.id);
    try {
      setPreferences(await searchApi.addPreference(ingredient.id, type));
      toast.success(
        type === "AVOIDED"
          ? `${ingredient.standardName}을(를) 기피 성분에 추가했어요. 이 성분이 든 제품은 추천에서 빠져요.`
          : `${ingredient.standardName}을(를) 선호 성분에 추가했어요.`,
      );
    } catch (e) {
      toast.error(e);
    } finally {
      setSaving(null);
    }
  }

  if (ingredients.length === 0) {
    return (
      <div className="mt-6 rounded-card bg-surface-muted px-5 py-7 text-center">
        <Icon name="flask" size={28} className="mx-auto text-subtle" />
        <p className="mt-3 text-base font-bold break-keep text-ink">‘{query}’과(와) 이름이 맞는 성분이 없어요</p>
        <p className="mt-1.5 text-sm break-keep text-muted">
          성분은 표준명이나 다른 이름(예: 비타민B3)으로 찾을 수 있어요.
        </p>
        <Link
          href={searchPagePath({ ...parseSearchParams({}), q: query })}
          replace
          className="mt-3 inline-flex min-h-11 items-center text-sm font-bold text-brand underline underline-offset-2"
        >
          제품 결과 보기
        </Link>
      </div>
    );
  }

  return (
    <section aria-label="성분 검색 결과" className="mt-2">
      <ul className="flex flex-col divide-y divide-line">
        {ingredients.map((ingredient) => (
          <IngredientRow
            key={ingredient.id}
            ingredient={ingredient}
            preference={preferenceOf(preferences, ingredient.id)}
            signedIn={preferences !== null}
            saving={saving === ingredient.id}
            onAdd={(type) => add(ingredient, type)}
          />
        ))}
      </ul>
    </section>
  );
}

type IngredientRowProps = {
  ingredient: SearchIngredient;
  preference: PreferenceType | null;
  signedIn: boolean;
  saving: boolean;
  onAdd: (type: PreferenceType) => void;
};

function IngredientRow({ ingredient, preference, signedIn, saving, onAdd }: IngredientRowProps) {
  return (
    <li className="relative flex items-start gap-2 py-3.5">
      <Link
        href={`/ingredients/${ingredient.id}`}
        className="flex min-w-0 flex-1 gap-3 rounded-md focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
      >
        <span
          aria-hidden="true"
          className="flex size-10 shrink-0 items-center justify-center rounded-full bg-brand-light font-bold text-brand"
        >
          {Array.from(ingredient.standardName)[0]}
        </span>
        <span className="min-w-0 flex-1">
          <span className="flex flex-wrap items-center gap-x-2 gap-y-1">
            <strong className="text-base break-keep text-ink">{ingredient.standardName}</strong>
            {preference && (
              <span
                className={`rounded-sm px-1.5 py-0.5 text-xs font-medium ${
                  preference === "AVOIDED" ? "bg-badge-avoid-bg text-badge-avoid" : "bg-brand-light text-brand-dark"
                }`}
              >
                {LABEL[preference]}
              </span>
            )}
          </span>
          {ingredient.matchedAlias && (
            <span className="mt-0.5 block text-xs text-muted">‘{ingredient.matchedAlias}’(으)로 검색한 성분이에요</span>
          )}
          {ingredient.description && (
            <span className="mt-1 line-clamp-1 block text-sm text-ink">{ingredient.description}</span>
          )}
          <span className="mt-1 block text-xs text-muted">포함 제품 {formatCount(ingredient.productCount)}개</span>
        </span>
      </Link>
      <PreferenceMenu
        name={ingredient.standardName}
        preference={preference}
        signedIn={signedIn}
        saving={saving}
        onAdd={onAdd}
      />
    </li>
  );
}

type PreferenceMenuProps = Omit<IngredientRowProps, "ingredient"> & { name: string };

/**
 * 성분 옆 ⋯ 메뉴. 열면 첫 항목으로 초점을 옮기고, Esc·바깥 누르기로 닫으며 버튼으로 초점을 돌려준다.
 * 이미 등록된 목록의 항목은 "등록됨"으로 비활성화한다.
 */
function PreferenceMenu({ name, preference, signedIn, saving, onAdd }: PreferenceMenuProps) {
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const button = useRef<HTMLButtonElement>(null);
  const menu = useRef<HTMLDivElement>(null);
  const menuId = useId();

  useEffect(() => {
    if (!open) return;
    menu.current?.querySelector<HTMLButtonElement>("button:not(:disabled)")?.focus();
    const onPointer = (e: PointerEvent) => {
      if (!menu.current?.contains(e.target as Node) && !button.current?.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener("pointerdown", onPointer);
    return () => document.removeEventListener("pointerdown", onPointer);
  }, [open]);

  function close() {
    setOpen(false);
    button.current?.focus();
  }

  function choose(type: PreferenceType) {
    close();
    if (!signedIn) {
      toast.info("선호·기피 성분은 로그인하면 등록할 수 있어요.");
      router.push(loginPath(`${window.location.pathname}${window.location.search}`));
      return;
    }
    onAdd(type);
  }

  return (
    <div className="relative shrink-0">
      <button
        ref={button}
        type="button"
        aria-label={`${name} 더보기`}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-controls={open ? menuId : undefined}
        disabled={saving}
        onClick={() => setOpen((v) => !v)}
        className="flex size-11 items-center justify-center rounded-md text-subtle hover:bg-surface-muted hover:text-ink focus-visible:outline-2 focus-visible:outline-brand disabled:cursor-wait disabled:opacity-50"
      >
        <Icon name="more" size={22} />
      </button>
      {open && (
        <div
          ref={menu}
          id={menuId}
          role="menu"
          aria-label={`${name} 등록`}
          onKeyDown={(e) => {
            if (e.key === "Escape") close();
            if (e.key === "ArrowDown" || e.key === "ArrowUp") {
              e.preventDefault();
              const items = Array.from(
                menu.current?.querySelectorAll<HTMLButtonElement>("button:not(:disabled)") ?? [],
              );
              const index = items.indexOf(document.activeElement as HTMLButtonElement);
              items[(index + (e.key === "ArrowDown" ? 1 : -1) + items.length) % items.length]?.focus();
            }
          }}
          className="absolute top-full right-0 z-10 mt-1 w-40 rounded-md border border-line bg-surface py-1 shadow-card"
        >
          {(["PREFERRED", "AVOIDED"] as const).map((type) => (
            <button
              key={type}
              type="button"
              role="menuitem"
              disabled={preference === type}
              onClick={() => choose(type)}
              className="flex min-h-11 w-full items-center px-4 text-left text-sm text-ink hover:bg-surface-muted focus-visible:bg-surface-muted focus-visible:outline-none disabled:text-muted"
            >
              {preference === type ? `${LABEL[type]}에 등록됨` : `${type === "PREFERRED" ? "선호" : "기피"}에 추가`}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
