import "server-only";

import { ImageResponse } from "next/og";

import { SITE } from "@/lib/site";

import { ogFonts } from "./fonts";
import { truncate } from "./text";

/** 공유 미리보기 이미지 크기 (카카오톡·페이스북·X 공통 권장 비율 1.91:1) */
export const OG_SIZE = { width: 1200, height: 630 };
export const OG_CONTENT_TYPE = "image/png";

/** 디자인 토큰과 같은 색 (globals.css) */
const COLOR = {
  brand: "#b4466e",
  brandLight: "#f9eef2",
  tint: "#fcf6f8",
  ink: "#222222",
  muted: "#766c6f",
  line: "#eee8ea",
};

type OgCardProps = {
  /** 위쪽 작은 꼬리표 (예: "상품", "성분") */
  eyebrow?: string;
  /** 큰 제목 (두 줄 정도로 자른다) */
  title: string;
  /** 제목 아래 보조 문구 (예: 브랜드, 영문 성분명) */
  subtitle?: string | null;
  /** 아래쪽 정보 줄 (예: "토너 · 180ml · 29,900원") */
  meta?: string | null;
};

/**
 * 공유 미리보기 카드 (FR-SHR-02). 상품 사진은 출처 이용 조건상 쓰지 않아 글자 카드로 만든다.
 * next/og(Satori)는 flex 레이아웃만 지원하므로 자식이 여럿인 요소는 모두 display:flex로 둔다.
 */
export async function ogCardResponse({ eyebrow, title, subtitle, meta }: OgCardProps): Promise<ImageResponse> {
  return new ImageResponse(
    <div
      style={{
        width: "100%",
        height: "100%",
        display: "flex",
        flexDirection: "column",
        justifyContent: "space-between",
        padding: "72px 80px",
        background: `linear-gradient(135deg, #ffffff 0%, ${COLOR.tint} 55%, ${COLOR.brandLight} 100%)`,
        fontFamily: "Noto Sans KR",
        color: COLOR.ink,
      }}
    >
      <div style={{ display: "flex", flexDirection: "column" }}>
        {eyebrow && (
          <div
            style={{
              display: "flex",
              alignSelf: "flex-start",
              padding: "8px 22px",
              borderRadius: 999,
              background: COLOR.brandLight,
              color: COLOR.brand,
              fontSize: 28,
            }}
          >
            {eyebrow}
          </div>
        )}
        {subtitle && (
          <div style={{ display: "flex", marginTop: 36, fontSize: 36, color: COLOR.muted }}>
            {truncate(subtitle, 40)}
          </div>
        )}
        <div
          style={{
            display: "flex",
            marginTop: subtitle ? 12 : 40,
            // 긴 이름(화학 성분명 등)은 글자를 줄이고 30자에서 잘라 두 줄을 넘지 않게 한다 (아래 로고 줄이 밀리지 않게)
            fontSize: Array.from(title).length > 16 ? 54 : 68,
            lineHeight: 1.25,
            wordBreak: "keep-all",
          }}
        >
          {truncate(title, 30)}
        </div>
        {meta && (
          <div style={{ display: "flex", marginTop: 28, fontSize: 34, color: COLOR.ink, wordBreak: "keep-all" }}>
            {truncate(meta, 48)}
          </div>
        )}
      </div>
      <div
        style={{
          display: "flex",
          alignItems: "center",
          justifyContent: "space-between",
          borderTop: `2px solid ${COLOR.line}`,
          paddingTop: 28,
        }}
      >
        <div style={{ display: "flex", fontSize: 44, color: COLOR.brand, letterSpacing: -1 }}>{SITE.name}</div>
        {/* 제목이 태그라인이면(사이트 기본 카드) 같은 말을 두 번 쓰지 않는다 */}
        {title !== SITE.tagline && (
          <div style={{ display: "flex", fontSize: 28, color: COLOR.muted }}>{SITE.tagline}</div>
        )}
      </div>
    </div>,
    { ...OG_SIZE, fonts: await ogFonts() },
  );
}
