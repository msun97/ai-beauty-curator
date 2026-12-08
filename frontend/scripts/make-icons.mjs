/**
 * PWA 앱 아이콘을 만든다 (NFR-UX-05). 한 번 돌려 만든 PNG를 public/icons에 커밋한다.
 * 정식 아이콘 디자인이 생기면 이 스크립트 대신 그 PNG로 바꾼다.
 *
 *   node scripts/make-icons.mjs
 *
 * 공유 미리보기와 같은 도구(next/og)와 저장소의 Noto Sans KR Bold로 그려 외부에 기대지 않는다.
 * - any: 브랜드 색 둥근 사각형 위에 흰 "p"
 * - maskable: 기기가 원·물방울 등으로 잘라도 글자가 남게 바탕을 꽉 채우고 글자를 안쪽 80% 안에 둔다
 * - apple: iOS는 모서리를 알아서 둥글게 깎으므로 바탕을 꽉 채운다
 */
import { readFile, writeFile } from "node:fs/promises";
import { join } from "node:path";

import { ImageResponse } from "next/og.js";
import { createElement as h } from "react";

const BRAND = "#B4466E";
const root = process.cwd();
const font = await readFile(join(root, "assets/fonts/NotoSansKR-Bold.otf"));

/** @param {{ size: number, rounded: boolean, glyphRatio: number }} o */
function icon({ size, rounded, glyphRatio }) {
  return h(
    "div",
    {
      style: {
        width: size,
        height: size,
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        background: BRAND,
        borderRadius: rounded ? size * 0.22 : 0,
        color: "#FFFFFF",
        fontFamily: "Noto Sans KR",
        fontSize: size * glyphRatio,
        fontWeight: 700,
        // 소문자 p는 아래로 내려가는 글자라 시각 중심을 조금 올린다
        paddingBottom: size * glyphRatio * 0.36,
        letterSpacing: "-0.04em",
      },
    },
    "p",
  );
}

const targets = [
  { file: "icon-192.png", size: 192, rounded: true, glyphRatio: 0.72 },
  { file: "icon-512.png", size: 512, rounded: true, glyphRatio: 0.72 },
  { file: "icon-maskable-512.png", size: 512, rounded: false, glyphRatio: 0.55 },
  { file: "apple-touch-icon.png", size: 180, rounded: false, glyphRatio: 0.68 },
];

for (const t of targets) {
  const res = new ImageResponse(icon(t), {
    width: t.size,
    height: t.size,
    fonts: [{ name: "Noto Sans KR", data: font, weight: 700, style: "normal" }],
  });
  await writeFile(join(root, "public/icons", t.file), Buffer.from(await res.arrayBuffer()));
  console.log(`public/icons/${t.file}`);
}
