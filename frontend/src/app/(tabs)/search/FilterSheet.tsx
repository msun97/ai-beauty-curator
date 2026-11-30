"use client";

import { useEffect, useId, useState } from "react";

import { BottomSheet } from "@/components/ui/BottomSheet";
import { Button } from "@/components/ui/Button";
import { Chip } from "@/components/ui/Chip";
import { TextField } from "@/components/ui/TextField";
import { formatCount } from "@/lib/format";
import type { SearchParams } from "@/lib/search/params";
import { searchApi } from "@/lib/search/searchApi";
import type { Brand, ProductSort } from "@/lib/search/types";

const SORT_OPTIONS: { value: ProductSort; label: string }[] = [
  { value: "POPULAR", label: "인기순" },
  { value: "LATEST", label: "최신순" },
  { value: "PRICE_ASC", label: "낮은 가격순" },
  { value: "PRICE_DESC", label: "높은 가격순" },
];

/** 자주 쓰는 가격대 (원) */
const PRICE_PRESETS: {
  label: string;
  min: number | null;
  max: number | null;
}[] = [
  { label: "1만 원 이하", min: null, max: 10000 },
  { label: "1~3만 원", min: 10000, max: 30000 },
  { label: "3~5만 원", min: 30000, max: 50000 },
  { label: "5만 원 이상", min: 50000, max: null },
];

type Draft = {
  sort: ProductSort;
  brandId: number | null;
  minPrice: string;
  maxPrice: string;
};

function toDraft(params: SearchParams): Draft {
  return {
    sort: params.sort,
    brandId: params.brandId,
    minPrice: params.minPrice === null ? "" : String(params.minPrice),
    maxPrice: params.maxPrice === null ? "" : String(params.maxPrice),
  };
}

function toPrice(value: string): number | null {
  const digits = value.replace(/[^0-9]/g, "");
  return digits ? Number(digits.slice(0, 9)) : null;
}

type FilterSheetProps = {
  open: boolean;
  onClose: () => void;
  params: SearchParams;
  onApply: (next: Pick<SearchParams, "sort" | "brandId" | "minPrice" | "maxPrice">) => void;
};

/**
 * 제품 필터 바텀시트 (FR-SRC-02): 정렬, 브랜드, 가격 범위.
 * 고르는 동안은 임시로 들고 있다가 "적용"을 눌러야 결과가 바뀐다. 브랜드 목록은 처음 열 때 불러온다.
 */
export function FilterSheet({ open, onClose, params, onApply }: FilterSheetProps) {
  const [draft, setDraft] = useState<Draft>(() => toDraft(params));
  const [brands, setBrands] = useState<Brand[] | null>(null);
  const [brandError, setBrandError] = useState(false);
  const [priceError, setPriceError] = useState<string | undefined>();
  const brandId = useId();

  // 열 때마다 지금 적용된 값에서 시작한다
  const [wasOpen, setWasOpen] = useState(open);
  if (open !== wasOpen) {
    setWasOpen(open);
    if (open) {
      setDraft(toDraft(params));
      setPriceError(undefined);
    }
  }

  useEffect(() => {
    if (!open || brands !== null) return;
    let cancelled = false;
    searchApi
      .brands()
      .then((list) => !cancelled && setBrands(list))
      .catch(() => !cancelled && setBrandError(true));
    return () => {
      cancelled = true;
    };
  }, [open, brands]);

  function apply() {
    const minPrice = toPrice(draft.minPrice);
    const maxPrice = toPrice(draft.maxPrice);
    if (minPrice !== null && maxPrice !== null && minPrice > maxPrice) {
      setPriceError("최소 가격이 최대 가격보다 클 수 없어요.");
      return;
    }
    onApply({ sort: draft.sort, brandId: draft.brandId, minPrice, maxPrice });
  }

  return (
    <BottomSheet
      open={open}
      onClose={onClose}
      title="필터"
      footer={
        <div className="flex gap-2">
          <Button
            variant="secondary"
            className="flex-1"
            onClick={() => {
              setDraft({
                sort: "POPULAR",
                brandId: null,
                minPrice: "",
                maxPrice: "",
              });
              setPriceError(undefined);
            }}
          >
            초기화
          </Button>
          <Button className="flex-[2]" onClick={apply}>
            적용
          </Button>
        </div>
      }
    >
      <div className="flex flex-col gap-7">
        <fieldset>
          <legend className="mb-2 text-base font-bold">정렬</legend>
          <div className="flex flex-wrap gap-2">
            {SORT_OPTIONS.map((option) => (
              <Chip
                key={option.value}
                selected={draft.sort === option.value}
                onClick={() => setDraft((d) => ({ ...d, sort: option.value }))}
              >
                {option.label}
              </Chip>
            ))}
          </div>
        </fieldset>

        <div>
          <label htmlFor={brandId} className="mb-2 block text-base font-bold">
            브랜드
          </label>
          <select
            id={brandId}
            value={draft.brandId ?? ""}
            onChange={(e) =>
              setDraft((d) => ({
                ...d,
                brandId: e.target.value ? Number(e.target.value) : null,
              }))
            }
            disabled={brands === null && !brandError}
            className="h-12 w-full rounded-md border border-line-strong bg-surface px-4 text-base text-ink focus-visible:outline-2 focus-visible:outline-brand disabled:opacity-60"
          >
            <option value="">{brands === null && !brandError ? "브랜드를 불러오는 중…" : "전체 브랜드"}</option>
            {/* 이미 고른 브랜드가 목록을 불러오기 전에도 보이도록 */}
            {brands === null && draft.brandId !== null && <option value={draft.brandId}>선택한 브랜드</option>}
            {brands?.map((brand) => (
              <option key={brand.id} value={brand.id}>
                {brand.name} ({formatCount(brand.productCount)})
              </option>
            ))}
          </select>
          {brandError && <p className="mt-1.5 text-xs text-danger">브랜드 목록을 불러오지 못했어요.</p>}
        </div>

        <fieldset>
          <legend className="mb-2 text-base font-bold">가격</legend>
          <div className="flex flex-wrap gap-2">
            {PRICE_PRESETS.map((preset) => {
              const selected = toPrice(draft.minPrice) === preset.min && toPrice(draft.maxPrice) === preset.max;
              return (
                <Chip
                  key={preset.label}
                  selected={selected}
                  onClick={() => {
                    setPriceError(undefined);
                    setDraft((d) =>
                      selected
                        ? { ...d, minPrice: "", maxPrice: "" }
                        : {
                            ...d,
                            minPrice: preset.min === null ? "" : String(preset.min),
                            maxPrice: preset.max === null ? "" : String(preset.max),
                          },
                    );
                  }}
                >
                  {preset.label}
                </Chip>
              );
            })}
          </div>
          <div className="mt-3 grid grid-cols-2 gap-3">
            <TextField
              label="최소 가격(원)"
              inputMode="numeric"
              value={draft.minPrice}
              onChange={(e) => {
                setPriceError(undefined);
                setDraft((d) => ({
                  ...d,
                  minPrice: e.target.value.replace(/[^0-9]/g, "").slice(0, 9),
                }));
              }}
              placeholder="0"
            />
            <TextField
              label="최대 가격(원)"
              inputMode="numeric"
              value={draft.maxPrice}
              onChange={(e) => {
                setPriceError(undefined);
                setDraft((d) => ({
                  ...d,
                  maxPrice: e.target.value.replace(/[^0-9]/g, "").slice(0, 9),
                }));
              }}
              placeholder="제한 없음"
              error={priceError}
            />
          </div>
          <p className="mt-2 text-xs text-muted">가격을 정하면 가격 정보가 없는 제품은 빠져요.</p>
        </fieldset>
      </div>
    </BottomSheet>
  );
}
