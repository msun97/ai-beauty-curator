"use client";

import { useEffect, useState } from "react";

import { BottomSheet } from "@/components/ui/BottomSheet";
import { Button } from "@/components/ui/Button";
import { Checkbox } from "@/components/ui/Checkbox";
import { cardFileName, SKIN_INFO_ITEMS, type ShareCardContent, type SkinInfoItem } from "@/lib/share/cardContent";
import { CARD_SIZE, drawCard } from "@/lib/share/drawCard";
import { downloadImage, shareImage } from "@/lib/share/shareImage";
import { toast } from "@/lib/toast";

type ShareCardSheetProps = {
  open: boolean;
  onClose: () => void;
  /** 시트 제목 */
  title: string;
  /** 고른 피부 정보로 카드 내용을 만든다 */
  buildContent: (items: ReadonlySet<SkinInfoItem>) => ShareCardContent;
  /** 처음에 골라 둘 피부 정보. 궁합 카드는 아무것도 고르지 않은 채 시작한다 (사용자가 고른 것만 보이게) */
  defaultItems?: SkinInfoItem[];
  /** 피부 정보를 고를 수 없을 때(프로필을 불러오지 못함) false */
  canPickSkinInfo?: boolean;
  /** 공유 창을 띄웠거나 내려받았을 때 (공유 기록 등) */
  onShared?: () => void;
};

/**
 * 공유 카드 만들기 (FR-SHR-03·04). 카드에 넣을 피부 정보를 고르면 미리보기를 다시 그리고, 이미지로 저장하거나 공유한다.
 * 카드는 브라우저에서만 그려 서버로 보내지 않는다.
 */
export function ShareCardSheet({
  open,
  onClose,
  title,
  buildContent,
  defaultItems = [],
  canPickSkinInfo = true,
  onShared,
}: ShareCardSheetProps) {
  const [items, setItems] = useState<ReadonlySet<SkinInfoItem>>(() => new Set(defaultItems));
  const [card, setCard] = useState<{ blob: Blob; url: string } | null>(null);
  const [failed, setFailed] = useState(false);
  const [busy, setBusy] = useState(false);
  const content = buildContent(items);
  const contentKey = JSON.stringify(content);

  // 열려 있을 때만, 고른 항목이 바뀔 때마다 다시 그린다
  useEffect(() => {
    if (!open) return;
    let cancelled = false;
    let url: string | null = null;
    drawCard(JSON.parse(contentKey) as ShareCardContent)
      .then((blob) => {
        if (cancelled) return;
        url = URL.createObjectURL(blob);
        setCard({ blob, url });
        setFailed(false);
      })
      .catch(() => {
        if (!cancelled) setFailed(true);
      });
    return () => {
      cancelled = true;
      if (url) URL.revokeObjectURL(url);
    };
  }, [open, contentKey]);

  function toggle(item: SkinInfoItem, checked: boolean) {
    setItems((prev) => {
      const next = new Set(prev);
      if (checked) next.add(item);
      else next.delete(item);
      return next;
    });
  }

  async function share() {
    if (!card) return;
    setBusy(true);
    try {
      const result = await shareImage(card.blob, cardFileName(content.title), content.title);
      if (result === "downloaded") toast.success("카드 이미지를 저장했어요.");
      if (result !== "cancelled") onShared?.();
    } finally {
      setBusy(false);
    }
  }

  function save() {
    if (!card) return;
    downloadImage(card.blob, cardFileName(content.title));
    toast.success("카드 이미지를 저장했어요.");
    onShared?.();
  }

  return (
    <BottomSheet
      open={open}
      onClose={onClose}
      title={title}
      footer={
        <div className="flex gap-2">
          <Button variant="secondary" className="flex-1" onClick={save} disabled={!card}>
            이미지 저장
          </Button>
          <Button className="flex-1" onClick={share} disabled={!card} loading={busy}>
            공유하기
          </Button>
        </div>
      }
    >
      <div
        className="mx-auto flex w-full max-w-[280px] items-center justify-center overflow-hidden rounded-card border border-line bg-surface-muted"
        style={{ aspectRatio: `${CARD_SIZE.width} / ${CARD_SIZE.height}` }}
      >
        {card ? (
          // 브라우저에서 만든 이미지(blob 주소)라 next/image를 쓰지 않는다
          // eslint-disable-next-line @next/next/no-img-element
          <img src={card.url} alt={`공유 카드 미리보기: ${content.title}`} className="size-full object-contain" />
        ) : failed ? (
          <p className="px-4 text-center text-sm text-muted">카드를 만들지 못했어요. 다시 열어 주세요.</p>
        ) : (
          <div aria-label="카드를 만드는 중" className="size-full animate-pulse bg-surface-muted motion-reduce:animate-none" />
        )}
      </div>

      {canPickSkinInfo && (
        <fieldset className="mt-5">
          <legend className="text-base font-bold">카드에 넣을 피부 정보</legend>
          <p className="mt-0.5 text-sm text-muted">고른 정보만 카드에 보여요. 고르지 않으면 넣지 않아요.</p>
          <div className="mt-2 flex flex-col">
            {SKIN_INFO_ITEMS.map(({ item, label }) => (
              <Checkbox key={item} checked={items.has(item)} onChange={(e) => toggle(item, e.target.checked)}>
                {label}
              </Checkbox>
            ))}
          </div>
        </fieldset>
      )}
    </BottomSheet>
  );
}
