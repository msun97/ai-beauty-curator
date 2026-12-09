import type { Metadata, Viewport } from "next";
import { Manrope, Noto_Sans_KR } from "next/font/google";
import { SessionExpiryHandler } from "@/components/auth/SessionExpiryHandler";
import { OfflineBanner } from "@/components/pwa/OfflineBanner";
import { ServiceWorkerRegister } from "@/components/pwa/ServiceWorkerRegister";
import { Toaster } from "@/components/ui/Toaster";
import { APP_ICONS, THEME_COLOR } from "@/lib/pwa";
import { resolveSiteUrl, SITE } from "@/lib/site";
import "./globals.css";

/* next/font: 빌드 시 글꼴을 내려받아 같은 도메인에서 제공 (외부 요청 없음, 레이아웃 흔들림 방지) */
const notoSansKr = Noto_Sans_KR({
  subsets: ["latin"],
  weight: ["400", "500", "700"],
  variable: "--font-noto-sans-kr",
  display: "swap",
});

const manrope = Manrope({
  subsets: ["latin"],
  weight: ["600", "700", "800"],
  variable: "--font-manrope",
  display: "swap",
});

export const metadata: Metadata = {
  // 공유 미리보기 이미지·링크를 전체 주소로 만들 기준 주소 (배포 때 SITE_URL로 설정)
  metadataBase: resolveSiteUrl(),
  // 하위 페이지는 "제품 상세 | pickly"처럼 표시된다
  title: { default: `${SITE.name} - ${SITE.tagline}`, template: `%s | ${SITE.name}` },
  description: SITE.description,
  applicationName: SITE.name,
  // 홈 화면 아이콘과 iOS 전체 화면 실행 (NFR-UX-05). iOS는 manifest만으로는 주소창 없이 열리지 않는다
  icons: { apple: APP_ICONS.apple },
  appleWebApp: { capable: true, title: SITE.name, statusBarStyle: "default" },
  openGraph: { siteName: SITE.name, locale: "ko_KR", type: "website" },
  // 메신저·SNS 미리보기를 큰 이미지 카드로 (FR-SHR-02)
  twitter: { card: "summary_large_image" },
};

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  viewportFit: "cover", // 아이폰 홈 인디케이터 영역(safe-area-inset)을 계산할 수 있게 함
  themeColor: THEME_COLOR,
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="ko" className={`${notoSansKr.variable} ${manrope.variable} h-full antialiased`}>
      <body className="min-h-full flex flex-col">
        {children}
        <Toaster />
        <SessionExpiryHandler />
        <ServiceWorkerRegister />
        <OfflineBanner />
      </body>
    </html>
  );
}
