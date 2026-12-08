import type { MetadataRoute } from "next";

import { APP_ICONS, BACKGROUND_COLOR, THEME_COLOR } from "@/lib/pwa";
import { SITE } from "@/lib/site";

/**
 * 웹 앱 매니페스트 (NFR-UX-05). 홈 화면에 추가하면 주소창 없이 전체 화면(standalone)으로 홈부터 연다.
 * iOS는 이 파일만으로는 부족해 layout.tsx의 appleWebApp 설정을 함께 쓴다.
 */
export default function manifest(): MetadataRoute.Manifest {
  return {
    id: "/",
    name: `${SITE.name} - ${SITE.tagline}`,
    short_name: SITE.name,
    description: SITE.description,
    lang: "ko",
    dir: "ltr",
    start_url: "/",
    scope: "/",
    display: "standalone",
    orientation: "portrait",
    background_color: BACKGROUND_COLOR,
    theme_color: THEME_COLOR,
    categories: ["beauty", "lifestyle", "shopping"],
    icons: [
      { src: APP_ICONS.icon192, sizes: "192x192", type: "image/png", purpose: "any" },
      { src: APP_ICONS.icon512, sizes: "512x512", type: "image/png", purpose: "any" },
      { src: APP_ICONS.maskable512, sizes: "512x512", type: "image/png", purpose: "maskable" },
    ],
  };
}
