#!/usr/bin/env node
/**
 * 공유 미리보기 점검 (FR-SHR-02). 카카오톡·페이스북 수집기와 같은 User-Agent로 페이지를 받아
 * 수집기가 읽는 태그(og:*)와 미리보기 이미지를 검사한다.
 *
 *   node scripts/check-share-preview.mjs [기준 주소] [경로...]
 *   node scripts/check-share-preview.mjs https://ai-beauty-curator.vercel.app /products/1 /ingredients/1
 *
 * - og:title·og:description·og:url·og:image가 있는지
 * - og:url·og:image가 기준 주소(SITE_URL)로 시작하는 전체 주소인지, og:url이 canonical과 같은지
 * - 이미지가 200 + image/*로 오고, 실제 크기(PNG·JPEG)가 og:image:width/height와 같고 200×200 이상, 5MB 이하인지
 * - 페이지·이미지가 8초 안에 오는지 (수집기는 오래 기다리지 않는다)
 * 하나라도 어긋나면 종료 코드 1. 카카오·페이스북 공유 디버거(로그인 필요)에서 보는 항목을 로그인 없이 미리 확인하는 용도다.
 */

const CRAWLERS = {
  kakao: "kakaotalk-scrap/1.0 (+https://devtalk.kakao.com/)",
  facebook: "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)",
};
const TIMEOUT_MS = 8000;
const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
const MIN_IMAGE_SIDE = 200;
const REQUIRED = ["og:title", "og:description", "og:url", "og:image"];

const [base = "http://localhost:3100", ...pathArgs] = process.argv.slice(2);
const baseUrl = new URL(base);
const paths = pathArgs.length ? pathArgs : ["/", "/products/1", "/ingredients/1"];

/** 시간 제한을 둔 요청. 걸린 시간도 함께 돌려준다. */
async function timedFetch(url, userAgent) {
  const started = Date.now();
  const res = await fetch(url, {
    headers: { "User-Agent": userAgent },
    redirect: "follow",
    signal: AbortSignal.timeout(TIMEOUT_MS),
  });
  const body = Buffer.from(await res.arrayBuffer());
  return { res, body, ms: Date.now() - started };
}

/** <meta property|name="..." content="..."> → { 이름: 값 } (같은 이름은 처음 것) */
function readMeta(html) {
  const meta = {};
  for (const tag of html.match(/<meta\b[^>]*>/gi) ?? []) {
    const key = /(?:property|name)="([^"]+)"/i.exec(tag)?.[1];
    const content = /content="([^"]*)"/i.exec(tag)?.[1];
    if (key && content !== undefined && !(key in meta)) meta[key] = decodeEntities(content);
  }
  const canonical = /<link\b[^>]*rel="canonical"[^>]*href="([^"]+)"/i.exec(html)?.[1];
  return { meta, canonical: canonical && decodeEntities(canonical) };
}

function decodeEntities(text) {
  return text
    .replace(/&amp;/g, "&")
    .replace(/&quot;/g, '"')
    .replace(/&#x27;|&#39;/g, "'")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">");
}

/** PNG·JPEG 머리에서 가로·세로를 읽는다. 다른 형식이면 null. */
function imageSize(buf) {
  if (buf.length > 24 && buf.readUInt32BE(0) === 0x89504e47) {
    return { width: buf.readUInt32BE(16), height: buf.readUInt32BE(20) };
  }
  if (buf[0] === 0xff && buf[1] === 0xd8) {
    let i = 2;
    while (i + 9 < buf.length) {
      if (buf[i] !== 0xff) return null;
      const marker = buf[i + 1];
      const length = buf.readUInt16BE(i + 2);
      if (marker >= 0xc0 && marker <= 0xcf && ![0xc4, 0xc8, 0xcc].includes(marker)) {
        return { width: buf.readUInt16BE(i + 7), height: buf.readUInt16BE(i + 5) };
      }
      i += 2 + length;
    }
  }
  return null;
}

function isUnderBase(value) {
  try {
    const url = new URL(value);
    return url.origin === baseUrl.origin;
  } catch {
    return false;
  }
}

async function check(path, crawler, userAgent) {
  const problems = [];
  const pageUrl = new URL(path, baseUrl).href;
  const page = await timedFetch(pageUrl, userAgent);
  if (page.res.status !== 200) return { problems: [`페이지 응답 ${page.res.status}`] };
  const { meta, canonical } = readMeta(page.body.toString("utf8"));

  for (const key of REQUIRED) if (!meta[key]) problems.push(`${key} 없음`);
  for (const key of ["og:url", "og:image"]) {
    if (meta[key] && !isUnderBase(meta[key])) problems.push(`${key}가 기준 주소(${baseUrl.origin})가 아님: ${meta[key]}`);
  }
  if (canonical && meta["og:url"] && canonical !== meta["og:url"]) {
    problems.push(`og:url(${meta["og:url"]})과 canonical(${canonical})이 다름`);
  }

  let image = null;
  if (meta["og:image"]) {
    const img = await timedFetch(meta["og:image"], userAgent);
    const type = img.res.headers.get("content-type") ?? "";
    const size = imageSize(img.body);
    image = { ms: img.ms, bytes: img.body.length, size };
    if (img.res.status !== 200) problems.push(`이미지 응답 ${img.res.status}`);
    if (!type.startsWith("image/")) problems.push(`이미지 형식이 아님: ${type}`);
    if (img.body.length > MAX_IMAGE_BYTES) problems.push(`이미지가 5MB를 넘음: ${img.body.length}B`);
    if (!size) problems.push("이미지 크기를 읽지 못함 (PNG·JPEG 아님)");
    else {
      if (Math.min(size.width, size.height) < MIN_IMAGE_SIDE) problems.push(`이미지가 너무 작음: ${size.width}×${size.height}`);
      const declared = [meta["og:image:width"], meta["og:image:height"]].map(Number);
      if (declared[0] && (declared[0] !== size.width || declared[1] !== size.height)) {
        problems.push(`og:image:width/height(${declared.join("×")})와 실제 크기(${size.width}×${size.height})가 다름`);
      }
    }
  }
  return { problems, meta, pageMs: page.ms, image };
}

let failed = 0;
for (const path of paths) {
  for (const [crawler, userAgent] of Object.entries(CRAWLERS)) {
    let result;
    try {
      result = await check(path, crawler, userAgent);
    } catch (error) {
      result = { problems: [`요청 실패: ${error.name === "TimeoutError" ? `${TIMEOUT_MS}ms 넘김` : error.message}`] };
    }
    const ok = result.problems.length === 0;
    if (!ok) failed++;
    console.log(`${ok ? "OK  " : "FAIL"} ${crawler.padEnd(8)} ${path}`);
    if (result.meta) {
      console.log(`     제목: ${result.meta["og:title"] ?? "-"}`);
      console.log(`     설명: ${result.meta["og:description"] ?? "-"}`);
      console.log(`     주소: ${result.meta["og:url"] ?? "-"}`);
      const img = result.image;
      const imgInfo = img ? ` (${img.size ? `${img.size.width}×${img.size.height}, ` : ""}${Math.round(img.bytes / 1024)}KB, ${img.ms}ms)` : "";
      console.log(`     이미지: ${result.meta["og:image"] ?? "-"}${imgInfo}`);
      console.log(`     페이지 응답: ${result.pageMs}ms`);
    }
    for (const problem of result.problems) console.log(`     ! ${problem}`);
  }
}
console.log(failed ? `\n${failed}건 실패` : "\n모두 통과");
process.exit(failed ? 1 : 0);
