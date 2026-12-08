import "client-only";

import type { CompatBadgeCode } from "@/lib/compat/types";
import { SITE } from "@/lib/site";

import type { ShareCardContent } from "./cardContent";
import { wrapText } from "./wrapText";

/** 카드 크기 (인스타그램 피드·메신저에 맞는 4:5 세로) */
export const CARD_SIZE = { width: 1080, height: 1350 };

/** 디자인 토큰과 같은 색 (globals.css) */
const COLOR = {
  brand: "#b4466e",
  brandLight: "#f9eef2",
  tint: "#fcf6f8",
  ink: "#222222",
  inkStrong: "#292326",
  muted: "#766c6f",
  line: "#eee8ea",
  white: "#ffffff",
};

const BADGE_COLOR: Record<CompatBadgeCode, { fg: string; bg: string }> = {
  GOOD: { fg: "#277a50", bg: "#e8f6ee" },
  CHECK: { fg: "#865c05", bg: "#fff5d9" },
  AVOID: { fg: "#b84848", bg: "#ffebeb" },
  NO_DATA: { fg: "#716b6d", bg: "#f0eeee" },
};

const CHIPS_LABEL = "내 피부";
const FOOTER_NOTE = "성분 정보를 바탕으로 한 참고 정보예요";

const PAD = 96;
const INNER = CARD_SIZE.width - PAD * 2;

/**
 * 공유 카드를 캔버스에 그려 PNG로 돌려준다 (FR-SHR-03·04).
 * 브라우저에서 그려 서버로 보내지 않는다. 고른 피부 정보가 서버에 남지 않게 하려는 것이다.
 * 글꼴은 화면과 같은 본문 글꼴(next/font)을 쓰고, 카드에 쓸 글자가 다 받아질 때까지 기다린다.
 */
export async function drawCard(content: ShareCardContent): Promise<Blob> {
  const style = getComputedStyle(document.body);
  const family = style.fontFamily || "sans-serif";
  // 로고는 화면 로고와 같은 영문 글꼴(--font-display, 800)로 그린다
  const displayFamily = style.getPropertyValue("--font-display").trim() || family;
  const font = (size: number, weight = 400) => `${weight} ${size}px ${family}`;
  const logoFont = `800 44px ${displayFamily}`;
  await loadFonts([
    [font(34, 700), content.eyebrow],
    [font(40), content.subtitle],
    [font(72, 700), content.title],
    [font(40, 700), content.badge?.label],
    [font(42), content.body],
    [font(34), CHIPS_LABEL],
    [font(36, 700), content.chips.join("")],
    [logoFont, SITE.name],
    [font(26), FOOTER_NOTE],
    [font(28, 700), content.link],
  ]);

  const canvas = document.createElement("canvas");
  canvas.width = CARD_SIZE.width;
  canvas.height = CARD_SIZE.height;
  const ctx = canvas.getContext("2d");
  if (!ctx) throw new Error("캔버스를 쓸 수 없어요");

  const measure = (s: string) => ctx.measureText(s).width;

  const background = ctx.createLinearGradient(0, 0, CARD_SIZE.width, CARD_SIZE.height);
  background.addColorStop(0, COLOR.white);
  background.addColorStop(0.55, COLOR.tint);
  background.addColorStop(1, COLOR.brandLight);
  ctx.fillStyle = background;
  ctx.fillRect(0, 0, CARD_SIZE.width, CARD_SIZE.height);
  ctx.textBaseline = "top";

  let y = PAD;

  // 꼬리표
  ctx.font = font(34, 700);
  y = pill(ctx, content.eyebrow, PAD, y, { fg: COLOR.brand, bg: COLOR.brandLight }, 34, 22, 10) + 56;

  if (content.subtitle) {
    ctx.font = font(40);
    ctx.fillStyle = COLOR.muted;
    for (const line of wrapText(content.subtitle, INNER, measure, 1)) {
      ctx.fillText(line, PAD, y);
      y += 56;
    }
    y += 4;
  }

  ctx.font = font(72, 700);
  ctx.fillStyle = COLOR.ink;
  for (const line of wrapText(content.title, INNER, measure, 3)) {
    ctx.fillText(line, PAD, y);
    y += 92;
  }

  if (content.badge) {
    y += 36;
    ctx.font = font(40, 700);
    y = pill(ctx, content.badge.label, PAD, y, BADGE_COLOR[content.badge.code] ?? BADGE_COLOR.NO_DATA, 40, 28, 12);
  }

  if (content.body) {
    y += 36;
    ctx.font = font(42);
    ctx.fillStyle = COLOR.ink;
    for (const line of wrapText(content.body, INNER, measure, 3)) {
      ctx.fillText(line, PAD, y);
      y += 62;
    }
  }

  if (content.chips.length > 0) {
    y += 48;
    ctx.font = font(34);
    ctx.fillStyle = COLOR.muted;
    ctx.fillText(CHIPS_LABEL, PAD, y);
    y += 60;
    ctx.font = font(36, 700);
    let x = PAD;
    for (const chip of content.chips) {
      const width = measure(chip) + 48;
      if (x > PAD && x + width > PAD + INNER) {
        x = PAD;
        y += 90;
      }
      pill(ctx, chip, x, y, { fg: COLOR.ink, bg: COLOR.white }, 36, 24, 10, COLOR.line);
      x += width + 16;
    }
  }

  // 아래 서비스 이름과 고지
  const footerY = CARD_SIZE.height - PAD - 40;
  ctx.strokeStyle = COLOR.line;
  ctx.lineWidth = 2;
  ctx.beginPath();
  ctx.moveTo(PAD, footerY - 36);
  ctx.lineTo(PAD + INNER, footerY - 36);
  ctx.stroke();
  drawLogo(ctx, logoFont, PAD, footerY);
  // 오른쪽: 찾아올 주소(있으면)와 고지
  const right = (text: string) => PAD + INNER - measure(text);
  if (content.link) {
    ctx.font = font(28, 700);
    ctx.fillStyle = COLOR.ink;
    const link = wrapText(content.link, INNER - 260, measure, 1)[0] ?? content.link;
    ctx.fillText(link, right(link), footerY - 6);
  }
  ctx.font = font(26);
  ctx.fillStyle = COLOR.muted;
  ctx.fillText(FOOTER_NOTE, right(FOOTER_NOTE), content.link ? footerY + 34 : footerY + 12);

  return new Promise((resolve, reject) => {
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error("이미지를 만들지 못했어요"))), "image/png");
  });
}

/**
 * 카드에 쓸 글자를 미리 받아 둔다.
 * 한글 글꼴은 글자 묶음(unicode-range)별로 나뉘어 화면에 나온 글자만 받아지므로, document.fonts.ready만 기다리면
 * 화면에 없던 글자는 캔버스에 기본 글꼴로 그려진다. 못 받아도 그리기는 계속한다 (기본 글꼴로 그려질 뿐).
 */
async function loadFonts(entries: [font: string, text: string | null | undefined][]): Promise<void> {
  await Promise.all(
    entries
      .filter((entry): entry is [string, string] => Boolean(entry[1]))
      .map(([spec, text]) => document.fonts.load(spec, text).catch(() => [])),
  );
  await document.fonts.ready;
}

/** 서비스 로고: 화면 로고처럼 "pick"은 브랜드 색, "ly"는 진한 글자색 */
function drawLogo(ctx: CanvasRenderingContext2D, font: string, x: number, y: number) {
  ctx.font = font;
  const head = SITE.name.slice(0, 4);
  ctx.fillStyle = COLOR.brand;
  ctx.fillText(head, x, y);
  ctx.fillStyle = COLOR.inkStrong;
  ctx.fillText(SITE.name.slice(4), x + ctx.measureText(head).width, y);
}

/** 둥근 꼬리표를 그리고 아래 끝 y를 돌려준다. 글꼴은 미리 정해 두고, 그 글자 크기를 fontSize로 넘긴다 */
function pill(
  ctx: CanvasRenderingContext2D,
  text: string,
  x: number,
  y: number,
  tone: { fg: string; bg: string },
  fontSize: number,
  padX: number,
  padY: number,
  border?: string,
): number {
  const width = ctx.measureText(text).width + padX * 2;
  const height = fontSize * 1.3 + padY * 2;
  ctx.beginPath();
  ctx.roundRect(x, y, width, height, height / 2);
  ctx.fillStyle = tone.bg;
  ctx.fill();
  if (border) {
    ctx.strokeStyle = border;
    ctx.lineWidth = 2;
    ctx.stroke();
  }
  ctx.fillStyle = tone.fg;
  ctx.textBaseline = "middle";
  ctx.fillText(text, x + padX, y + height / 2);
  ctx.textBaseline = "top";
  return y + height;
}
