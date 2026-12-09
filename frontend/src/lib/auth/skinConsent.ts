/**
 * 피부 정보 수집·이용 동의 상태 (FIX-013). 백엔드 ResSkinDataConsentDTO와 같은 모양.
 * 철회하면 피부 정보가 바로 지워지고 궁합·추천을 쓸 수 없으며, 다시 동의하면 피부 프로필을 새로 입력한다.
 */
export type SkinDataConsent = {
  agreed: boolean;
  /** 동의 시각(ISO). 동의하지 않았으면 없음 */
  agreedAt?: string | null;
};

export const SKIN_CONSENT_PATH = "/api/users/me/consents/skin-data";

/** 철회하면 지워지는 정보 (백엔드 SkinDataConsentService.SKIN_DATA_TABLES와 같게) */
export const SKIN_DATA_DELETED_ITEMS = [
  "피부 타입·민감성·피부 고민, 관심 카테고리, 예산",
  "선호·기피 성분",
  "추천 결과 (추천에 쓴 피부 정보 포함)",
] as const;

const DATE_FORMAT = new Intl.DateTimeFormat("ko-KR", {
  timeZone: "Asia/Seoul",
  year: "numeric",
  month: "long",
  day: "numeric",
});

/** "2026년 11월 30일" (한국 시간 기준). 값이 없거나 잘못됐으면 null */
export function formatConsentDate(iso: string | null | undefined): string | null {
  if (!iso) return null;
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? null : DATE_FORMAT.format(date);
}
