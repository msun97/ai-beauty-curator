"use client";

import Link from "next/link";
import { useState, type ReactNode } from "react";

import { CompatBadge } from "@/components/product/CompatBadge";
import { Icon } from "@/components/ui/Icon";
import { compatPath } from "@/lib/compat/paths";
import {
  columnTitle,
  compatCellPlaceholder,
  ingredientName,
  summarizeIngredients,
  topicTrends,
  visibleChips,
} from "@/lib/compare/compareDisplay";
import type { CompareColumn, CompareCompatStatus } from "@/lib/compare/types";
import { formatPrice } from "@/lib/format";

type CompareTableProps = {
  columns: CompareColumn[];
  compatStatus: CompareCompatStatus;
  /** 열 빼기. 처리 중이면 그 열의 버튼을 막는다 */
  onRemove: (productId: number) => void;
  removing: number | null;
};

/**
 * 비교 표 (FR-CMP-02·03). 항목명 열은 왼쪽에 고정하고 제품 열은 가로로 밀어 본다.
 * 행: 제품 → 가격 → 궁합 → 공통 성분 → 차이 성분 → 기피 성분 → 리뷰 경향 → 전성분(펼치기).
 * 공통·차이는 표준 성분 기준이라 매칭 전 성분은 넣지 않고 전성분에서만 보여준다.
 */
export function CompareTable({ columns, compatStatus, onRemove, removing }: CompareTableProps) {
  const [showAll, setShowAll] = useState(false);
  const summaries = columns.map((c) => summarizeIngredients(c.ingredients));
  const canSeeCompat = compatStatus === "AVAILABLE";

  return (
    // relative: 칸 안의 화면 읽기용 글자(sr-only, absolute)가 이 상자를 기준으로 잡혀 함께 가로로 밀리게 한다.
    // 없으면 그 글자들이 상자 밖(화면 전체) 기준으로 놓여 360px 화면이 옆으로 밀린다
    <div className="relative -mx-screen overflow-x-auto overscroll-x-contain">
      <table className="w-max min-w-full table-fixed border-separate border-spacing-0 text-sm">
        <caption className="sr-only">제품 비교표. 행은 비교 항목, 열은 제품이에요.</caption>
        <thead>
          <tr>
            <LabelCell as="td">
              <span className="sr-only">비교 항목</span>
            </LabelCell>
            {columns.map((c) => (
              <th key={c.product.id} scope="col" className={`${CELL} align-top font-normal`}>
                <ProductHead column={c} onRemove={onRemove} removing={removing === c.product.id} />
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          <Row label="가격">
            {columns.map((c) => (
              <td key={c.product.id} className={CELL}>
                <span className="font-bold text-ink">
                  {formatPrice(c.product.price) ?? <span className="font-normal text-muted">정보 없음</span>}
                </span>
                {c.product.volume && <span className="block text-xs text-muted">{c.product.volume}</span>}
              </td>
            ))}
          </Row>

          <Row label="궁합">
            {columns.map((c) => (
              <td key={c.product.id} className={CELL}>
                {c.compat ? (
                  <>
                    <CompatBadge code={c.compat.badge.code} label={c.compat.badge.label} />
                    <p className="mt-1.5 line-clamp-3 text-xs break-keep text-ink">{c.compat.reason}</p>
                    <Link
                      href={compatPath(c.product.id)}
                      className="mt-1 inline-flex min-h-11 items-center text-xs text-muted underline underline-offset-2 hover:text-ink focus-visible:outline-2 focus-visible:outline-brand"
                    >
                      근거 보기<span className="sr-only"> ({columnTitle(c)})</span>
                    </Link>
                  </>
                ) : (
                  <Muted>{canSeeCompat ? "-" : compatCellPlaceholder(compatStatus)}</Muted>
                )}
              </td>
            ))}
          </Row>

          <Row label="공통 성분">
            {summaries.map((s, idx) => (
              <td key={columns[idx].product.id} className={CELL}>
                {columns.length < 2 ? (
                  <Muted>제품을 더 담으면 보여요</Muted>
                ) : s.common.length > 0 ? (
                  <ChipList names={s.common} />
                ) : (
                  <Muted>없어요</Muted>
                )}
              </td>
            ))}
          </Row>

          <Row label="차이 성분">
            {summaries.map((s, idx) => (
              <td key={columns[idx].product.id} className={CELL}>
                {columns.length < 2 ? (
                  <Muted>제품을 더 담으면 보여요</Muted>
                ) : s.different.length > 0 ? (
                  <ChipList names={s.different} emphasis={s.avoided} />
                ) : (
                  <Muted>없어요</Muted>
                )}
                {columns.length >= 2 && s.unmatched > 0 && (
                  <p className="mt-1.5 text-2xs text-muted">확인 중인 성분 {s.unmatched}개는 전성분에서 볼 수 있어요</p>
                )}
              </td>
            ))}
          </Row>

          <Row label="기피 성분">
            {summaries.map((s, idx) => (
              <td key={columns[idx].product.id} className={CELL}>
                {!canSeeCompat ? (
                  <Muted>{compatCellPlaceholder(compatStatus)}</Muted>
                ) : s.avoided.length > 0 ? (
                  <>
                    <p className="flex flex-wrap gap-1">
                      {s.avoided.map((name) => (
                        <span key={name} className="rounded-sm bg-badge-avoid-bg px-1.5 py-0.5 font-bold text-badge-avoid">
                          {name}
                        </span>
                      ))}
                    </p>
                    <p className="mt-1 text-xs text-badge-avoid">{s.avoided.length}개 포함</p>
                  </>
                ) : (
                  <span className="inline-flex items-center gap-1 font-medium text-badge-good">
                    <Icon name="tick" size={16} />
                    없어요
                  </span>
                )}
              </td>
            ))}
          </Row>

          <Row label="리뷰 경향">
            {columns.map((c) => (
              <td key={c.product.id} className={CELL}>
                <ReviewTrend column={c} />
              </td>
            ))}
          </Row>

          <tr>
            <LabelCell>
              <span className="block">전성분</span>
              <button
                type="button"
                onClick={() => setShowAll((v) => !v)}
                aria-expanded={showAll}
                className="mt-1 inline-flex min-h-11 min-w-11 items-center text-xs font-medium text-brand underline underline-offset-2 focus-visible:outline-2 focus-visible:outline-brand"
              >
                {showAll ? "접기" : "펼치기"}
              </button>
            </LabelCell>
            {columns.map((c) => (
              <td key={c.product.id} className={CELL}>
                {showAll ? (
                  <ol className="flex flex-col gap-1 text-xs">
                    {c.ingredients.map((i) => (
                      <li key={i.order} className="flex gap-1.5">
                        <span className="w-5 shrink-0 text-right text-muted">{i.order}</span>
                        <span
                          className={
                            i.avoided
                              ? "rounded-sm bg-badge-avoid-bg px-1 font-bold text-badge-avoid"
                              : i.common && columns.length >= 2
                                ? "font-medium text-brand-dark"
                                : "text-ink"
                          }
                        >
                          {ingredientName(i)}
                          {i.avoided && <span className="sr-only"> (기피 성분)</span>}
                          {!i.avoided && i.common && columns.length >= 2 && <span className="sr-only"> (공통 성분)</span>}
                        </span>
                      </li>
                    ))}
                  </ol>
                ) : (
                  <Muted>{c.ingredients.length > 0 ? `${c.ingredients.length}개` : "정보 없음"}</Muted>
                )}
              </td>
            ))}
          </tr>
        </tbody>
      </table>
    </div>
  );
}

const CELL = "w-40 min-w-40 border-b border-line px-3 py-3 align-top";

/** 왼쪽에 고정되는 항목명 칸 */
function LabelCell({ children, as = "th" }: { children: ReactNode; as?: "th" | "td" }) {
  const className =
    "sticky left-0 z-10 w-[84px] min-w-[84px] border-r border-b border-line bg-surface py-3 pr-2 pl-screen text-left align-top text-xs font-bold text-muted";
  return as === "th" ? (
    <th scope="row" className={className}>
      {children}
    </th>
  ) : (
    <td className={className}>{children}</td>
  );
}

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <tr>
      <LabelCell>{label}</LabelCell>
      {children}
    </tr>
  );
}

function Muted({ children }: { children: ReactNode }) {
  return <span className="text-xs text-muted">{children}</span>;
}

/** 성분 이름 칩. 기피 성분은 강조하고 늘 보인다. 많으면 접어 두고 개수만 알린다 (전성분에서 모두 볼 수 있다) */
function ChipList({ names, emphasis = [] }: { names: string[]; emphasis?: string[] }) {
  const { shown, hidden } = visibleChips(names, emphasis);
  return (
    <>
      <ul className="flex flex-wrap gap-1">
        {shown.map((name) => {
          const avoided = emphasis.includes(name);
          return (
            <li
              key={name}
              className={`rounded-sm px-1.5 py-0.5 text-xs ${
                avoided ? "bg-badge-avoid-bg font-bold text-badge-avoid" : "bg-surface-muted text-ink"
              }`}
            >
              {name}
              {avoided && <span className="sr-only"> (기피 성분)</span>}
            </li>
          );
        })}
      </ul>
      {hidden > 0 && <p className="mt-1.5 text-2xs text-muted">외 {hidden}개는 전성분에서 볼 수 있어요</p>}
    </>
  );
}

/** 열 머리: 이미지, 브랜드, 상품명(상세로 가는 링크), 빼기 버튼 */
function ProductHead({
  column,
  onRemove,
  removing,
}: {
  column: CompareColumn;
  onRemove: (productId: number) => void;
  removing: boolean;
}) {
  const { product } = column;
  return (
    <div className="relative">
      <button
        type="button"
        onClick={() => onRemove(product.id)}
        disabled={removing}
        aria-label={`${columnTitle(column)} 비교에서 빼기`}
        className="group absolute -top-2.5 -right-2.5 z-[1] flex size-11 items-center justify-center rounded-full text-muted hover:text-ink focus-visible:outline-2 focus-visible:outline-brand disabled:opacity-50"
      >
        {/* 보이는 원은 작게 두고 누르는 자리는 44px로 넓힌다 */}
        <span className="flex size-8 items-center justify-center rounded-full bg-surface/90 shadow-soft">
          <Icon name="close" size={14} />
        </span>
      </button>
      <Link
        href={`/products/${product.id}`}
        className="block rounded-md focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-brand"
      >
        <div className="relative flex aspect-square items-center justify-center overflow-hidden rounded-md bg-brand-tint">
          {product.imageUrl ? (
            // 외부 판매처 이미지라 도메인을 미리 알 수 없어 next/image 대신 img를 쓴다
            // eslint-disable-next-line @next/next/no-img-element
            <img src={product.imageUrl} alt="" className="absolute inset-0 size-full object-cover" />
          ) : (
            <span aria-hidden="true" className="font-display text-3xl font-bold text-brand/60">
              {Array.from(product.brandName)[0]}
            </span>
          )}
        </div>
        <span className="mt-2 block text-xs text-muted">{product.brandName}</span>
        <span className="mt-0.5 line-clamp-2 block text-sm font-bold break-keep text-ink">{product.name}</span>
      </Link>
    </div>
  );
}

/** 리뷰 주제별 긍정 비율 막대. 집계 전이면 안내 */
function ReviewTrend({ column }: { column: CompareColumn }) {
  const trends = topicTrends(column.reviewTopics);
  if (trends.length === 0) return <Muted>아직 분석한 리뷰가 없어요</Muted>;
  return (
    <ul className="flex flex-col gap-1.5">
      {trends.map((t) => (
        <li key={t.topic} className="text-xs">
          <div className="flex items-baseline justify-between gap-1">
            <span className="text-ink">{t.label}</span>
            <span className="text-muted">
              {t.positiveRate === null ? "언급 없음" : `긍정 ${t.positiveRate}%`}
              {t.total > 0 && <span className="sr-only">, 리뷰 {t.total}건</span>}
              {t.lowSample && <span className="ml-0.5 text-badge-check">·참고용</span>}
            </span>
          </div>
          <span aria-hidden="true" className="mt-0.5 block h-1.5 overflow-hidden rounded-full bg-surface-muted">
            <span className="block h-full rounded-full bg-brand" style={{ width: `${t.positiveRate ?? 0}%` }} />
          </span>
        </li>
      ))}
    </ul>
  );
}
