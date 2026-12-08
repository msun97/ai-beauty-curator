/**
 * 카드 이미지를 어떻게 저장하게 할지 (FR-SHR-03·04).
 * - 앱 안 브라우저(카카오톡·인스타그램 등)는 내려받기(download)가 막히거나 아무 일도 일어나지 않는다
 *   → 저장 버튼 대신 미리보기 이미지를 길게 눌러 저장하라고 안내한다
 * - iOS Safari는 내려받으면 사진 앱이 아니라 파일 앱에 저장된다 → 저장 버튼은 두고 길게 눌러 사진에 저장하는 방법을 함께 알린다
 */
export type SaveSupport = { canDownload: boolean; longPressHint: boolean };

const IN_APP = /KAKAOTALK|Instagram|FBAN|FBAV|Line\/|NAVER\(inapp|DaumApps|everytimeApp|BAND\//i;

export function isInAppBrowser(userAgent: string): boolean {
  return IN_APP.test(userAgent);
}

/** iPadOS는 데스크톱 Safari처럼 Macintosh라고 알려 오므로 터치 지원으로 가린다 */
export function isIOS(userAgent: string, maxTouchPoints = 0): boolean {
  return /iPhone|iPad|iPod/.test(userAgent) || (/Macintosh/.test(userAgent) && maxTouchPoints > 1);
}

export function saveSupport(userAgent: string, maxTouchPoints = 0): SaveSupport {
  if (isInAppBrowser(userAgent)) return { canDownload: false, longPressHint: true };
  if (isIOS(userAgent, maxTouchPoints)) return { canDownload: true, longPressHint: true };
  return { canDownload: true, longPressHint: false };
}

/** 서버에서 그릴 때와 알 수 없을 때: 저장 버튼만 */
export const DEFAULT_SAVE_SUPPORT: SaveSupport = { canDownload: true, longPressHint: false };

export const LONG_PRESS_HINT = "미리보기 이미지를 길게 눌러 사진으로 저장할 수 있어요.";
export const IN_APP_HINT = "이 앱 안에서는 이미지를 바로 저장할 수 없어요. 미리보기 이미지를 길게 눌러 저장하거나, 다른 브라우저로 열어 주세요.";
