/** PWA 공통 값 (NFR-UX-05). manifest·iOS 설정·서비스 워커 등록이 함께 쓴다 */

/** 브랜드 색 (globals.css --color-brand). 상태 표시줄·작업 전환 화면 색 */
export const THEME_COLOR = "#B4466E";

/** 화면 바탕 (globals.css --color-surface). 앱을 켤 때 잠깐 보이는 첫 화면 색 */
export const BACKGROUND_COLOR = "#FFFFFF";

export const APP_ICONS = {
  icon192: "/icons/icon-192.png",
  icon512: "/icons/icon-512.png",
  maskable512: "/icons/icon-maskable-512.png",
  apple: "/icons/apple-touch-icon.png",
} as const;
