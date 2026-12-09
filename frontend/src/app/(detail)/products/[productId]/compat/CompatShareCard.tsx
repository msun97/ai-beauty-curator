"use client";

import { useState } from "react";

import { ShareCardSheet } from "@/components/share/ShareCardSheet";
import { Button } from "@/components/ui/Button";
import { Icon } from "@/components/ui/Icon";
import type { CompatResult } from "@/lib/compat/types";
import type { ProductDetail } from "@/lib/product/types";
import type { SkinProfile } from "@/lib/profile/types";
import { compatCardContent } from "@/lib/share/cardContent";
import { recordProductShare } from "@/lib/share/recordShare";

type CompatShareCardProps = {
  product: Pick<ProductDetail, "id" | "name" | "brand">;
  result: Pick<CompatResult, "badge" | "reason">;
  /** 불러오지 못했으면 null (피부 정보 없이 카드를 만든다) */
  profile: SkinProfile | null;
  /** 카드에 찍을 서비스 주소 (배포 주소가 없으면 null) */
  siteHost: string | null;
};

/**
 * 궁합 결과 공유 카드 (FR-SHR-03): 상품명, 궁합 배지, 이유 한 줄을 담은 이미지 카드.
 * 피부 정보는 사용자가 고른 항목만 넣고, 처음에는 아무것도 고르지 않은 채 연다.
 */
export function CompatShareCard({ product, result, profile, siteHost }: CompatShareCardProps) {
  const [open, setOpen] = useState(false);
  return (
    <>
      <Button variant="secondary" className="mt-4 w-full" onClick={() => setOpen(true)}>
        <Icon name="share" size={18} />
        결과 카드로 공유하기
      </Button>
      <ShareCardSheet
        open={open}
        onClose={() => setOpen(false)}
        title="궁합 결과 카드"
        canPickSkinInfo={profile !== null}
        buildContent={(items) =>
          compatCardContent({
            brandName: product.brand.name,
            productName: product.name,
            badge: result.badge,
            reason: result.reason,
            profile,
            items,
            productId: product.id,
            siteHost,
          })
        }
        onShared={() => recordProductShare(product.id)}
      />
    </>
  );
}
