"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState, type FormEvent } from "react";

import { AdminCard, AdminPageHeader, Badge, SelectField, TextAreaField, formatDateTime } from "@/components/admin/AdminUi";
import { Button, buttonClassName } from "@/components/ui/Button";
import { Chip } from "@/components/ui/Chip";
import { FormAlert } from "@/components/ui/FormAlert";
import { TextField } from "@/components/ui/TextField";
import { adminApi } from "@/lib/admin/adminApi";
import { ADMIN_PRODUCTS_PATH, adminProductPath } from "@/lib/admin/paths";
import type { AdminProduct, AdminProductOptions, AdminProductRequest } from "@/lib/admin/types";
import { ApiError, describeError } from "@/lib/api/errors";
import { toast } from "@/lib/toast";

const EMPTY: AdminProductRequest = {
  brand: "",
  name: "",
  categoryCode: "",
  description: "",
  imageUrl: "",
  volume: "",
  price: null,
  ingredients: "",
  skinTypes: [],
  concernCodes: [],
  sourceUrl: "",
  status: "ACTIVE",
};

type Field = keyof AdminProductRequest;
const FIELDS: Field[] = ["brand", "name", "categoryCode", "price", "volume", "imageUrl", "sourceUrl", "description", "ingredients", "concernCodes", "status"];

function toRequest(product: AdminProduct): AdminProductRequest {
  return {
    brand: product.brand,
    name: product.name,
    categoryCode: product.categoryCode,
    description: product.description ?? "",
    imageUrl: product.imageUrl ?? "",
    volume: product.volume ?? "",
    price: product.price,
    ingredients: product.ingredients.map((i) => i.rawName).join(", "),
    skinTypes: product.skinTypes,
    concernCodes: product.concernCodes,
    sourceUrl: product.sourceUrl ?? "",
    status: product.status,
  };
}

function toggle(list: string[], value: string): string[] {
  return list.includes(value) ? list.filter((v) => v !== value) : [...list, value];
}

/** 상품 등록·수정 (FR-ADM-01). productId가 없으면 새 상품 */
export function ProductForm({ productId }: { productId?: number }) {
  const router = useRouter();
  const [options, setOptions] = useState<AdminProductOptions | null>(null);
  const [values, setValues] = useState<AdminProductRequest>(EMPTY);
  const [saved, setSaved] = useState<AdminProduct | null>(null);
  const [loadError, setLoadError] = useState<unknown>(null);
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<Field, string>>>({});
  const [formError, setFormError] = useState<ReturnType<typeof describeError> | null>(null);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    let cancelled = false;
    Promise.all([adminApi.productOptions(), productId ? adminApi.product(productId) : Promise.resolve(null)])
      .then(([opts, product]) => {
        if (cancelled) return;
        setOptions(opts);
        if (product) {
          setValues(toRequest(product));
          setSaved(product);
        } else {
          setValues((prev) => ({ ...prev, categoryCode: prev.categoryCode || opts.categories[0]?.code || "" }));
        }
      })
      .catch((e) => !cancelled && setLoadError(e));
    return () => {
      cancelled = true;
    };
  }, [productId]);

  function update<K extends Field>(key: K, value: AdminProductRequest[K]) {
    setValues((prev) => ({ ...prev, [key]: value }));
    if (fieldErrors[key]) setFieldErrors((prev) => ({ ...prev, [key]: undefined }));
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) return;
    const errors: Partial<Record<Field, string>> = {};
    if (!values.brand.trim()) errors.brand = "브랜드를 입력해 주세요.";
    if (!values.name.trim()) errors.name = "상품명을 입력해 주세요.";
    if (!values.categoryCode) errors.categoryCode = "카테고리를 골라 주세요.";
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }
    setSubmitting(true);
    setFormError(null);
    try {
      const result = productId ? await adminApi.updateProduct(productId, values) : await adminApi.createProduct(values);
      const unmatched = result.ingredients.filter((i) => i.ingredientId === null).length;
      toast.success(unmatched > 0 ? `저장했어요. 매칭되지 않은 성분이 ${unmatched}개 있어요.` : "저장했어요.");
      setSaved(result);
      setValues(toRequest(result));
      if (!productId) router.replace(adminProductPath(result.id));
    } catch (e) {
      if (e instanceof ApiError) {
        const next: Partial<Record<Field, string>> = {};
        FIELDS.forEach((field) => {
          const message = e.fieldMessage(field);
          if (message) next[field] = message;
        });
        setFieldErrors(next);
        if (Object.keys(next).length === 0) setFormError(describeError(e));
      } else {
        setFormError(describeError(e));
      }
    } finally {
      setSubmitting(false);
    }
  }

  if (loadError) {
    const { message, traceId } = describeError(loadError);
    return (
      <div className="flex flex-col items-start gap-4">
        <FormAlert message={message} traceId={traceId} />
        <Link href={ADMIN_PRODUCTS_PATH} className={buttonClassName("secondary", "min-h-11")}>
          목록으로
        </Link>
      </div>
    );
  }

  const title = productId ? "상품 수정" : "상품 등록";
  return (
    <>
      <AdminPageHeader
        title={title}
        description={saved ? `마지막 수정 ${formatDateTime(saved.updatedAt)}` : "브랜드는 이름이 같으면 기존 브랜드에, 없으면 새로 만들어요."}
        actions={
          <Link href={ADMIN_PRODUCTS_PATH} className={buttonClassName("ghost", "min-h-11")}>
            목록으로
          </Link>
        }
      />
      {!options ? (
        <div role="status" aria-label="상품 정보를 불러오는 중" className="h-96 animate-pulse rounded-card bg-line motion-reduce:animate-none" />
      ) : (
        <form onSubmit={submit} noValidate className="grid gap-6 lg:grid-cols-[1fr_320px]">
          <div className="flex flex-col gap-6">
            <AdminCard title="기본 정보">
              <div className="grid gap-4 sm:grid-cols-2">
                <TextField label="브랜드" value={values.brand} onChange={(e) => update("brand", e.target.value)} error={fieldErrors.brand} maxLength={100} required />
                <TextField label="상품명" value={values.name} onChange={(e) => update("name", e.target.value)} error={fieldErrors.name} maxLength={200} required />
                <SelectField label="카테고리" value={values.categoryCode} onChange={(e) => update("categoryCode", e.target.value)} error={fieldErrors.categoryCode} required>
                  {options.categories.map((c) => (
                    <option key={c.code} value={c.code}>
                      {c.name}
                    </option>
                  ))}
                </SelectField>
                <TextField
                  label="가격(원)"
                  inputMode="numeric"
                  value={values.price === null ? "" : String(values.price)}
                  onChange={(e) => {
                    const digits = e.target.value.replace(/\D/g, "");
                    update("price", digits ? Number(digits) : null);
                  }}
                  error={fieldErrors.price}
                  hint="모르면 비워 두세요."
                  className="[&_input]:tabular-nums"
                />
                <TextField label="용량" value={values.volume} onChange={(e) => update("volume", e.target.value)} error={fieldErrors.volume} placeholder="예: 50ml" maxLength={50} />
                <TextField label="이미지 주소" type="url" value={values.imageUrl} onChange={(e) => update("imageUrl", e.target.value)} error={fieldErrors.imageUrl} placeholder="https://" maxLength={500} />
              </div>
              <TextAreaField label="설명" value={values.description} onChange={(e) => update("description", e.target.value)} error={fieldErrors.description} maxLength={2000} className="mt-4" />
            </AdminCard>

            <AdminCard title="전성분" description="제품에 표기된 순서대로 쉼표로 나눠 붙여 넣어 주세요. 저장하면 표준 성분과 자동으로 연결돼요.">
              <TextAreaField
                label="전성분"
                value={values.ingredients}
                onChange={(e) => update("ingredients", e.target.value)}
                error={fieldErrors.ingredients}
                placeholder="정제수, 글리세린, 나이아신아마이드, …"
                rows={6}
              />
              {saved && saved.ingredients.length > 0 && <IngredientMatches product={saved} />}
            </AdminCard>

            <AdminCard title="출처" description="상품 정보를 확인한 곳이에요. 상품 상세의 출처 링크로 보여요.">
              <TextField label="출처 주소" type="url" value={values.sourceUrl} onChange={(e) => update("sourceUrl", e.target.value)} error={fieldErrors.sourceUrl} placeholder="https://" maxLength={500} />
            </AdminCard>
          </div>

          <div className="flex flex-col gap-6">
            <AdminCard title="노출">
              <SelectField label="노출 상태" value={values.status} onChange={(e) => update("status", e.target.value as AdminProductRequest["status"])} hint="숨기면 서비스 검색·상세에서 보이지 않아요.">
                <option value="ACTIVE">노출</option>
                <option value="HIDDEN">숨김</option>
              </SelectField>
            </AdminCard>
            <AdminCard title="맞는 피부">
              <fieldset>
                <legend className="text-sm font-medium text-ink">피부 타입</legend>
                <div className="mt-2 flex flex-wrap gap-2">
                  {options.skinTypes.map((t) => (
                    <Chip key={t.code} selected={values.skinTypes.includes(t.code)} onClick={() => update("skinTypes", toggle(values.skinTypes, t.code))}>
                      {t.name}
                    </Chip>
                  ))}
                </div>
              </fieldset>
              <fieldset className="mt-4">
                <legend className="text-sm font-medium text-ink">피부 고민</legend>
                <div className="mt-2 flex flex-wrap gap-2">
                  {options.concerns.map((c) => (
                    <Chip key={c.code} selected={values.concernCodes.includes(c.code)} onClick={() => update("concernCodes", toggle(values.concernCodes, c.code))}>
                      {c.name}
                    </Chip>
                  ))}
                </div>
                {fieldErrors.concernCodes && <p className="mt-2 text-xs text-danger">{fieldErrors.concernCodes}</p>}
              </fieldset>
            </AdminCard>
            <div className="flex flex-col gap-3 lg:sticky lg:top-6">
              {formError && <FormAlert message={formError.message} traceId={formError.traceId} />}
              <Button type="submit" loading={submitting} className="w-full">
                {productId ? "저장하기" : "등록하기"}
              </Button>
            </div>
          </div>
        </form>
      )}
    </>
  );
}

/** 저장된 전성분의 매칭 결과. 매칭 안 된 성분은 성분 사전에 별칭을 추가해야 궁합 계산에 쓰인다 */
function IngredientMatches({ product }: { product: AdminProduct }) {
  const unmatched = product.ingredients.filter((i) => i.ingredientId === null);
  return (
    <div className="mt-4 rounded-md bg-surface-muted p-4">
      <p className="text-sm font-medium text-ink">
        매칭 결과{" "}
        <span className="tabular-nums text-muted">
          {product.ingredients.length - unmatched.length}/{product.ingredients.length}
        </span>
      </p>
      <ul className="mt-2 flex flex-wrap gap-1.5">
        {product.ingredients.map((ingredient, index) => (
          <li key={`${ingredient.rawName}-${index}`} title={ingredient.standardName ?? "매칭 안 됨"}>
            {ingredient.ingredientId === null ? <Badge tone="danger">{ingredient.rawName}</Badge> : <Badge>{ingredient.rawName}</Badge>}
          </li>
        ))}
      </ul>
      {unmatched.length > 0 && (
        <p className="mt-2 text-xs text-pretty text-muted">빨간 성분은 표준 성분을 찾지 못했어요. 표기를 확인하거나 성분 사전에 별칭을 추가해 주세요.</p>
      )}
    </div>
  );
}
