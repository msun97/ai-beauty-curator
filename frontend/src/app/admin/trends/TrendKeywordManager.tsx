"use client";

import { useEffect, useState, type FormEvent } from "react";

import { AdminCard, AdminPageHeader, Badge, EmptyState, TableSkeleton, formatDateTime } from "@/components/admin/AdminUi";
import { Button } from "@/components/ui/Button";
import { Chip } from "@/components/ui/Chip";
import { FormAlert } from "@/components/ui/FormAlert";
import { TextField } from "@/components/ui/TextField";
import { Toggle } from "@/components/ui/Toggle";
import { adminApi } from "@/lib/admin/adminApi";
import type { TrendKeywordGroup, TrendTarget, TrendTargetType } from "@/lib/admin/types";
import { ApiError, describeError } from "@/lib/api/errors";
import { toast } from "@/lib/toast";

const MAX_KEYWORDS = 5;
const TARGET_LABEL: Record<TrendTargetType, string> = { PRODUCT: "상품", INGREDIENT: "성분" };

type Draft = {
  id: number | null;
  targetType: TrendTargetType;
  target: TrendTarget | null;
  groupName: string;
  keywords: string;
  excludeKeywords: string;
  active: boolean;
};

const EMPTY_DRAFT: Draft = { id: null, targetType: "PRODUCT", target: null, groupName: "", keywords: "", excludeKeywords: "", active: true };

function splitWords(value: string): string[] {
  return value.split(",").map((v) => v.trim()).filter(Boolean);
}

function toDraft(group: TrendKeywordGroup): Draft {
  return {
    id: group.id,
    targetType: group.targetType ?? "PRODUCT",
    target: group.targetId !== null ? { id: group.targetId, name: group.targetName ?? "" } : null,
    groupName: group.groupName,
    keywords: group.keywords.join(", "),
    excludeKeywords: group.excludeKeywords.join(", "),
    active: group.active,
  };
}

/**
 * 트렌드 키워드 그룹 (FR-ADM-09). 매주 월요일 수집 작업이 켜진 그룹의 검색어로 네이버 검색량을 모은다.
 * 그룹이 없는 상품·성분은 외부 관심도 없이 서비스 안 행동(조회·저장 등)으로만 순위를 매긴다.
 */
export function TrendKeywordManager() {
  const [groups, setGroups] = useState<TrendKeywordGroup[] | null>(null);
  const [loadError, setLoadError] = useState<ReturnType<typeof describeError> | null>(null);
  const [draft, setDraft] = useState<Draft>(EMPTY_DRAFT);
  // 저장할 때마다 올려 목록을 다시 불러온다
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let cancelled = false;
    adminApi.trendKeywords().then(
      (result) => {
        if (cancelled) return;
        setGroups(result);
        setLoadError(null);
      },
      (e) => {
        if (cancelled) return;
        setLoadError(describeError(e));
        setGroups([]);
      },
    );
    return () => {
      cancelled = true;
    };
  }, [version]);

  return (
    <>
      <AdminPageHeader
        title="트렌드 관리"
        description="상품·성분마다 네이버에서 찾을 검색어를 등록해요. 다음 주간 수집(매주 월요일 04:00)부터 검색량을 모아 순위에 반영해요."
      />
      <div className="grid gap-6 lg:grid-cols-[1fr_380px]">
        <AdminCard title="키워드 그룹">
          {loadError && <FormAlert message={loadError.message} traceId={loadError.traceId} />}
          {groups === null ? (
            <TableSkeleton label="키워드 그룹을 불러오는 중" />
          ) : groups.length === 0 ? (
            <EmptyState message="아직 키워드 그룹이 없어요. 오른쪽에서 첫 그룹을 등록해 주세요." />
          ) : (
            <ul className="divide-y divide-line">
              {groups.map((group) => (
                <li key={group.id} className="flex items-start gap-4 py-3">
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-medium text-ink">{group.groupName}</span>
                      {group.anchor ? (
                        <Badge tone="brand">기준</Badge>
                      ) : group.active ? (
                        <Badge tone="success">수집 중</Badge>
                      ) : (
                        <Badge>꺼짐</Badge>
                      )}
                    </div>
                    <p className="mt-0.5 truncate text-xs text-muted">
                      {group.anchor ? "모든 수집 요청의 상대값 기준" : `${TARGET_LABEL[group.targetType ?? "PRODUCT"]} · ${group.targetName ?? "-"}`}
                    </p>
                    <p className="mt-1 text-sm text-pretty text-ink">{group.keywords.join(", ")}</p>
                    {group.excludeKeywords.length > 0 && (
                      <p className="mt-0.5 text-xs text-muted">제외: {group.excludeKeywords.join(", ")}</p>
                    )}
                  </div>
                  <div className="flex shrink-0 flex-col items-end gap-1">
                    {!group.anchor && (
                      <Button variant="secondary" className="min-h-10 px-3 text-sm" onClick={() => setDraft(toDraft(group))}>
                        수정
                      </Button>
                    )}
                    <span className="text-2xs text-muted tabular-nums">{formatDateTime(group.updatedAt)}</span>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </AdminCard>
        <KeywordGroupForm
          // 저장하면 version이 바뀌어 폼을 새로 그린다 (입력값·처리 중 상태 초기화)
          key={`${draft.id ?? "new"}-${version}`}
          initial={draft}
          onCancel={() => setDraft(EMPTY_DRAFT)}
          onSaved={() => {
            setDraft(EMPTY_DRAFT);
            setVersion((v) => v + 1);
          }}
        />
      </div>
    </>
  );
}

type FormField = "targetId" | "groupName" | "keywords" | "excludeKeywords";

function KeywordGroupForm({ initial, onCancel, onSaved }: { initial: Draft; onCancel: () => void; onSaved: () => void }) {
  const [draft, setDraft] = useState<Draft>(initial);
  const [errors, setErrors] = useState<Partial<Record<FormField, string>>>({});
  const [formError, setFormError] = useState<ReturnType<typeof describeError> | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const editing = initial.id !== null;

  function update<K extends keyof Draft>(key: K, value: Draft[K]) {
    setDraft((prev) => ({ ...prev, [key]: value }));
    const field = key === "target" ? "targetId" : key;
    if (errors[field as FormField]) setErrors((prev) => ({ ...prev, [field]: undefined }));
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) return;
    const keywords = splitWords(draft.keywords);
    const next: Partial<Record<FormField, string>> = {};
    if (!draft.target) next.targetId = `${TARGET_LABEL[draft.targetType]}을 골라 주세요.`;
    if (!draft.groupName.trim()) next.groupName = "그룹 이름을 입력해 주세요.";
    if (keywords.length === 0) next.keywords = "검색어를 하나 이상 입력해 주세요.";
    else if (keywords.length > MAX_KEYWORDS) next.keywords = `검색어는 ${MAX_KEYWORDS}개까지 입력할 수 있어요.`;
    if (Object.keys(next).length > 0 || !draft.target) {
      setErrors(next);
      return;
    }
    setSubmitting(true);
    setFormError(null);
    const body = {
      targetType: draft.targetType,
      targetId: draft.target.id,
      groupName: draft.groupName.trim(),
      keywords,
      excludeKeywords: splitWords(draft.excludeKeywords),
      active: draft.active,
    };
    try {
      if (draft.id !== null) await adminApi.updateTrendKeyword(draft.id, body);
      else await adminApi.createTrendKeyword(body);
      toast.success(editing ? "키워드 그룹을 고쳤어요." : "키워드 그룹을 등록했어요.");
      onSaved();
    } catch (e) {
      if (e instanceof ApiError) {
        const fieldErrors: Partial<Record<FormField, string>> = {};
        (["targetId", "groupName", "keywords", "excludeKeywords"] as const).forEach((field) => {
          const message = e.fieldMessage(field);
          if (message) fieldErrors[field] = message;
        });
        setErrors(fieldErrors);
        if (Object.keys(fieldErrors).length === 0) setFormError(describeError(e));
      } else {
        setFormError(describeError(e));
      }
      setSubmitting(false);
    }
  }

  return (
    <AdminCard title={editing ? "그룹 수정" : "새 그룹"} className="self-start lg:sticky lg:top-6">
      <form onSubmit={submit} noValidate className="flex flex-col gap-4">
        <fieldset>
          <legend className="text-sm font-medium text-ink">대상</legend>
          <div className="mt-2 flex gap-2">
            {(["PRODUCT", "INGREDIENT"] as const).map((type) => (
              <Chip
                key={type}
                selected={draft.targetType === type}
                onClick={() => {
                  if (draft.targetType === type) return;
                  setDraft((prev) => ({ ...prev, targetType: type, target: null }));
                }}
              >
                {TARGET_LABEL[type]}
              </Chip>
            ))}
          </div>
        </fieldset>
        <TargetPicker
          type={draft.targetType}
          value={draft.target}
          error={errors.targetId}
          onChange={(target) => {
            update("target", target);
            if (target && !draft.groupName.trim()) update("groupName", target.name);
          }}
        />
        <TextField label="그룹 이름" value={draft.groupName} onChange={(e) => update("groupName", e.target.value)} error={errors.groupName} maxLength={100} hint="관리용 이름이에요. 겹칠 수 없어요." />
        <TextField
          label="검색어"
          value={draft.keywords}
          onChange={(e) => update("keywords", e.target.value)}
          error={errors.keywords}
          placeholder="레티놀 크림, retinol cream"
          hint={`사람들이 이 ${TARGET_LABEL[draft.targetType]}을 찾을 때 쓰는 말을 쉼표로 나눠 최대 ${MAX_KEYWORDS}개`}
        />
        <TextField
          label="제외어 (선택)"
          value={draft.excludeKeywords}
          onChange={(e) => update("excludeKeywords", e.target.value)}
          error={errors.excludeKeywords}
          hint="검색어 중 다른 뜻으로 많이 쓰여 수집에서 뺄 말"
        />
        <Toggle checked={draft.active} onChange={(checked) => update("active", checked)}>
          수집하기
        </Toggle>
        {formError && <FormAlert message={formError.message} traceId={formError.traceId} />}
        <div className="flex gap-2">
          {editing && (
            <Button variant="secondary" onClick={onCancel} className="flex-1">
              취소
            </Button>
          )}
          <Button type="submit" loading={submitting} className="flex-1">
            {editing ? "저장하기" : "등록하기"}
          </Button>
        </div>
      </form>
    </AdminCard>
  );
}

/** 상품·성분 검색 후 고르기. 결과는 버튼 목록이라 Tab·Enter로 고를 수 있다 */
function TargetPicker({ type, value, error, onChange }: { type: TrendTargetType; value: TrendTarget | null; error?: string; onChange: (target: TrendTarget | null) => void }) {
  const [query, setQuery] = useState("");
  const [results, setResults] = useState<TrendTarget[] | null>(null);
  const [searching, setSearching] = useState(false);
  const [searchError, setSearchError] = useState<string | null>(null);
  const label = TARGET_LABEL[type];

  async function search() {
    if (!query.trim()) return;
    setSearching(true);
    setSearchError(null);
    try {
      setResults(await adminApi.trendTargets(type, query.trim()));
    } catch (e) {
      setSearchError(describeError(e).message);
    } finally {
      setSearching(false);
    }
  }

  if (value) {
    return (
      <div className="flex flex-col gap-1.5">
        <span className="text-sm font-medium text-ink">{label}</span>
        <div className="flex items-center gap-2 rounded-md bg-surface-muted px-4 py-2">
          <span className="min-w-0 flex-1 truncate text-sm text-ink">{value.name}</span>
          <Button variant="ghost" className="min-h-10 px-2 text-sm" onClick={() => onChange(null)}>
            바꾸기
          </Button>
        </div>
      </div>
    );
  }

  return (
    <div className="flex flex-col gap-2">
      <TextField
        label={`${label} 검색`}
        type="search"
        value={query}
        onChange={(e) => setQuery(e.target.value)}
        onKeyDown={(e) => {
          if (e.key === "Enter") {
            e.preventDefault();
            void search();
          }
        }}
        placeholder={type === "PRODUCT" ? "상품명 또는 브랜드" : "성분 이름"}
        error={error ?? searchError ?? undefined}
        hint="입력하고 Enter"
        trailing={
          <Button variant="ghost" loading={searching} onClick={search} className="min-h-10 px-3 text-sm">
            찾기
          </Button>
        }
        className="[&_input]:pr-20"
      />
      {results !== null &&
        (results.length === 0 ? (
          <p className="text-xs text-muted">검색 결과가 없어요. 상품이면 먼저 상품 관리에서 등록해 주세요.</p>
        ) : (
          <ul aria-label={`${label} 검색 결과`} className="max-h-60 overflow-y-auto rounded-md border border-line">
            {results.map((target) => (
              <li key={target.id} className="border-b border-line last:border-0">
                <button
                  type="button"
                  onClick={() => onChange(target)}
                  className="flex min-h-11 w-full items-center px-4 text-left text-sm text-ink hover:bg-surface-muted focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-brand"
                >
                  <span className="truncate">{target.name}</span>
                </button>
              </li>
            ))}
          </ul>
        ))}
    </div>
  );
}
