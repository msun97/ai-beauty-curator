"use client";

import { useId, useRef, useState, type FormEvent } from "react";

import { AdminCard, TextAreaField } from "@/components/admin/AdminUi";
import { Button } from "@/components/ui/Button";
import { FormAlert } from "@/components/ui/FormAlert";
import { TextField } from "@/components/ui/TextField";
import { adminApi } from "@/lib/admin/adminApi";
import type { ReviewImportResult } from "@/lib/admin/types";
import { ApiError, describeError } from "@/lib/api/errors";
import { toast } from "@/lib/toast";

type Field = "file" | "sourceName" | "sourceUrl" | "usageTerms" | "collectedAt";

/**
 * 리뷰 파일(TSV) 일괄 등록 (FR-ADM-05). 이용 허락을 받은 출처의 리뷰만 올린다 (NFR-LEG-02).
 * "검사하기"로 오류를 먼저 확인하고, 문제가 없으면 "등록하기"로 저장한다.
 */
export function ReviewImportPanel() {
  const fileId = useId();
  const fileRef = useRef<HTMLInputElement>(null);
  const [file, setFile] = useState<File | null>(null);
  const [sourceName, setSourceName] = useState("");
  const [sourceUrl, setSourceUrl] = useState("");
  const [usageTerms, setUsageTerms] = useState("");
  const [collectedAt, setCollectedAt] = useState("");
  const [result, setResult] = useState<ReviewImportResult | null>(null);
  const [errors, setErrors] = useState<Partial<Record<Field, string>>>({});
  const [formError, setFormError] = useState<ReturnType<typeof describeError> | null>(null);
  const [busy, setBusy] = useState<"check" | "save" | null>(null);

  async function send(dryRun: boolean) {
    const next: Partial<Record<Field, string>> = {};
    if (!file) next.file = "리뷰 파일을 골라 주세요.";
    if (!sourceName.trim()) next.sourceName = "출처 이름을 적어 주세요.";
    if (Object.keys(next).length > 0 || !file) {
      setErrors(next);
      return;
    }
    const form = new FormData();
    form.set("file", file);
    form.set("sourceName", sourceName.trim());
    if (sourceUrl.trim()) form.set("sourceUrl", sourceUrl.trim());
    if (usageTerms.trim()) form.set("usageTerms", usageTerms.trim());
    if (collectedAt) form.set("collectedAt", collectedAt);
    form.set("dryRun", String(dryRun));
    setBusy(dryRun ? "check" : "save");
    setErrors({});
    setFormError(null);
    try {
      const report = await adminApi.importReviews(form);
      setResult(report);
      if (report.saved) {
        toast.success(`리뷰 ${report.newReviews}개를 등록했어요.`);
        setFile(null);
        if (fileRef.current) fileRef.current.value = "";
      }
    } catch (e) {
      if (e instanceof ApiError) {
        const fieldErrors: Partial<Record<Field, string>> = {};
        (["file", "sourceName", "sourceUrl", "usageTerms", "collectedAt"] as const).forEach((field) => {
          const message = e.fieldMessage(field);
          if (message) fieldErrors[field] = message;
        });
        setErrors(fieldErrors);
        if (Object.keys(fieldErrors).length === 0) setFormError(describeError(e));
      } else {
        setFormError(describeError(e));
      }
    } finally {
      setBusy(null);
    }
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    void send(false);
  }

  return (
    <AdminCard title="리뷰 파일 등록" description="이용 허락을 받은 출처의 리뷰만 올려 주세요. 탭으로 구분한 UTF-8 파일(.tsv)이에요.">
      <form onSubmit={submit} noValidate className="flex flex-col gap-4">
        <div className="flex flex-col gap-1.5">
          <label htmlFor={fileId} className="text-sm font-medium text-ink">
            파일<span className="ml-1 text-brand">*</span>
          </label>
          <input
            ref={fileRef}
            id={fileId}
            type="file"
            accept=".tsv,.txt,text/tab-separated-values,text/plain"
            aria-invalid={errors.file ? true : undefined}
            aria-describedby={`${fileId}-message`}
            onChange={(e) => {
              setFile(e.target.files?.[0] ?? null);
              setResult(null);
              if (errors.file) setErrors((prev) => ({ ...prev, file: undefined }));
            }}
            className="text-sm text-ink file:mr-3 file:min-h-10 file:rounded-sm file:border file:border-line-strong file:bg-surface file:px-3 file:text-sm file:font-bold file:text-ink hover:file:bg-surface-muted"
          />
          <p id={`${fileId}-message`} className={`text-xs ${errors.file ? "text-danger" : "text-muted"}`}>
            {errors.file ?? "열: brand, product, external_id, content, rating, skin_type, written_at"}
          </p>
        </div>
        <TextField label="출처 이름" value={sourceName} onChange={(e) => setSourceName(e.target.value)} error={errors.sourceName} maxLength={100} required />
        <TextField label="출처 주소 (선택)" type="url" value={sourceUrl} onChange={(e) => setSourceUrl(e.target.value)} error={errors.sourceUrl} placeholder="https://" maxLength={500} />
        <TextAreaField label="이용 조건" value={usageTerms} onChange={(e) => setUsageTerms(e.target.value)} error={errors.usageTerms} hint="새 출처면 꼭 적어 주세요. 기존 출처는 비우면 그대로 둬요." maxLength={2000} rows={3} />
        <TextField label="수집일 (선택)" type="date" value={collectedAt} onChange={(e) => setCollectedAt(e.target.value)} error={errors.collectedAt} />
        {formError && <FormAlert message={formError.message} traceId={formError.traceId} />}
        {result && <ImportReport result={result} />}
        <div className="flex gap-2">
          <Button variant="secondary" loading={busy === "check"} disabled={busy === "save"} onClick={() => send(true)} className="flex-1">
            검사하기
          </Button>
          <Button type="submit" loading={busy === "save"} disabled={busy === "check"} className="flex-1">
            등록하기
          </Button>
        </div>
      </form>
    </AdminCard>
  );
}

function ImportReport({ result }: { result: ReviewImportResult }) {
  return (
    <div role="status" className={`rounded-md px-4 py-3 text-sm ${result.errorCount > 0 ? "bg-danger-bg text-danger" : "bg-success-bg text-success"}`}>
      <p className="font-bold">
        {result.saved ? "등록했어요" : result.errorCount > 0 ? "고칠 곳이 있어요" : "문제없어요. 등록할 수 있어요"}
      </p>
      <p className="mt-0.5 tabular-nums">
        전체 {result.totalRows}줄 · 새 리뷰 {result.newReviews} · 중복 {result.duplicates} · 오류 {result.errorCount}
      </p>
      {result.errors.length > 0 && (
        <ul className="mt-2 max-h-40 list-disc overflow-y-auto pl-4 text-xs">
          {result.errors.map((error, index) => (
            <li key={`${error.lineNo}-${index}`}>
              {error.lineNo > 0 ? `${error.lineNo}행` : "파일"}
              {error.column ? ` (${error.column})` : ""}: {error.message}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
