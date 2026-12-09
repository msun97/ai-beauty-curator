"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";

import { LegalDocument } from "@/components/legal/LegalDocument";
import { BottomSheet } from "@/components/ui/BottomSheet";
import { Button } from "@/components/ui/Button";
import { LEGAL_DOCUMENTS } from "@/content/legal";
import { clientApi } from "@/lib/api/client";
import {
  formatConsentDate,
  SKIN_CONSENT_PATH,
  SKIN_DATA_DELETED_ITEMS,
  type SkinDataConsent,
} from "@/lib/auth/skinConsent";
import { toast } from "@/lib/toast";

/**
 * 마이 화면의 피부 정보 수집·이용 동의 (FIX-013).
 * - 동의한 상태: 동의일과 "동의 철회". 철회 전에 지워지는 정보와 못 쓰게 되는 기능을 시트로 안내한다.
 * - 철회한 상태: "동의하기". 동의서 전문을 시트로 보여주고 끝에서 동의받는다.
 */
export function SkinConsentCard({ initial }: { initial: SkinDataConsent }) {
  const router = useRouter();
  const [consent, setConsent] = useState(initial);
  const [sheetOpen, setSheetOpen] = useState(false);
  const [pending, setPending] = useState(false);
  const agreedDate = formatConsentDate(consent.agreedAt);

  async function change(method: "put" | "delete") {
    if (pending) return;
    setPending(true);
    try {
      const next =
        method === "put"
          ? await clientApi.put<SkinDataConsent>(SKIN_CONSENT_PATH)
          : await clientApi.delete<SkinDataConsent>(SKIN_CONSENT_PATH);
      setConsent(next);
      setSheetOpen(false);
      toast.success(
        next.agreed ? "피부 정보 수집·이용에 동의했어요." : "동의를 철회하고 피부 정보를 삭제했어요.",
      );
      router.refresh();
    } catch (e) {
      toast.error(e);
    } finally {
      setPending(false);
    }
  }

  return (
    <section aria-labelledby="skin-consent" className="rounded-card border border-line px-5 py-4">
      <div className="flex items-center justify-between gap-3">
        <div className="min-w-0">
          <h2 id="skin-consent" className="text-base font-bold">
            피부 정보 수집·이용 동의
          </h2>
          <p className="mt-0.5 text-sm text-muted">
            {consent.agreed
              ? agreedDate
                ? `${agreedDate}에 동의했어요`
                : "동의했어요"
              : "동의하지 않았어요. 궁합·추천을 쓰려면 동의가 필요해요."}
          </p>
        </div>
        <Button
          variant={consent.agreed ? "ghost" : "secondary"}
          className="shrink-0 px-3 text-sm"
          onClick={() => setSheetOpen(true)}
          aria-haspopup="dialog"
        >
          {consent.agreed ? "동의 철회" : "동의하기"}
        </Button>
      </div>

      {consent.agreed ? (
        <BottomSheet
          open={sheetOpen}
          onClose={() => setSheetOpen(false)}
          title="피부 정보 동의를 철회할까요?"
          footer={
            <div className="flex gap-2">
              <Button variant="secondary" className="flex-1" disabled={pending} onClick={() => setSheetOpen(false)}>
                취소
              </Button>
              <Button variant="danger" className="flex-1" loading={pending} onClick={() => change("delete")}>
                철회하기
              </Button>
            </div>
          }
        >
          <p className="text-base text-ink">철회하면 아래 정보가 바로 삭제돼요.</p>
          <ul className="mt-3 flex list-disc flex-col gap-1.5 pl-5 text-sm text-ink">
            {SKIN_DATA_DELETED_ITEMS.map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
          <ul className="mt-4 flex flex-col gap-1.5 text-xs text-muted">
            <li>피부 궁합과 맞춤 추천은 다시 동의하기 전까지 쓸 수 없어요.</li>
            <li>다시 동의하면 피부 프로필을 처음부터 새로 입력해야 해요.</li>
            <li>계정, 북마크, 비교 목록은 그대로 남아요.</li>
          </ul>
        </BottomSheet>
      ) : (
        <BottomSheet
          open={sheetOpen}
          onClose={() => setSheetOpen(false)}
          title={LEGAL_DOCUMENTS.skinConsent.title}
          footer={
            <Button className="w-full" loading={pending} onClick={() => change("put")}>
              동의하기
            </Button>
          }
        >
          <LegalDocument document={LEGAL_DOCUMENTS.skinConsent} sectionHeading="h3" />
        </BottomSheet>
      )}
    </section>
  );
}
