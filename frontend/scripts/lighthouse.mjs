#!/usr/bin/env node
/**
 * Lighthouse 모바일 측정 (NFR-PERF-03 LCP 2.5초, NFR-UX-03 접근성).
 *
 *   node scripts/lighthouse.mjs [기준 주소] [경로...] [--runs N]
 *   node scripts/lighthouse.mjs http://localhost:3100 / /search /login --runs 3
 *
 * - Lighthouse 기본 설정(모바일 기기 흉내, 느린 4G 흉내)으로 경로마다 N번 재고 LCP는 가운데 값을 쓴다.
 *   한 번만 재면 PC 상태에 따라 수백 ms씩 흔들리기 때문.
 * - 개발 서버(next dev)는 느리고 압축·최적화가 빠져 있으므로 next build && next start나 배포 주소로 잰다.
 * - 경로마다 LCP 요소와 실패한 접근성 항목을 보여 주고, 전체 보고서(JSON)는 lighthouse-reports/에 남긴다.
 * - 기준(LCP 2500ms 이하, 실패한 접근성 항목 0개)을 못 넘은 경로가 있으면 종료 코드 1.
 * - 로그인해야 보이는 화면은 환경 변수 LIGHTHOUSE_COOKIE에 쿠키(예: access_token=...)를 넣고 잰다.
 *   명령줄에 남지 않게 환경 변수로만 받고, 보고서 폴더의 임시 파일로 Lighthouse에 넘긴 뒤 지운다.
 * 컴퓨터에 설치된 Chrome을 쓴다. Lighthouse는 npx로 받아 쓰므로 package.json에 넣지 않는다 (배포 빌드에 필요 없음).
 */
import { spawnSync } from "node:child_process";
import { mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const LIGHTHOUSE = "lighthouse@12.8.2"; // 13.x는 Node 22.19 이상이 필요하다
const LCP_BUDGET_MS = 2500;
const DEFAULT_PATHS = ["/", "/search", "/login", "/signup", "/compare"];

const args = process.argv.slice(2);
const runsAt = args.indexOf("--runs");
const runs = runsAt >= 0 ? Math.max(1, Number(args.splice(runsAt, 2)[1]) || 1) : 3;
const [baseUrl = "http://localhost:3100", ...pathArgs] = args;
const paths = pathArgs.length ? pathArgs : DEFAULT_PATHS;

const reportDir = join(dirname(fileURLToPath(import.meta.url)), "..", "lighthouse-reports");
mkdirSync(reportDir, { recursive: true });

const cookie = process.env.LIGHTHOUSE_COOKIE?.trim();
const headersFile = join(reportDir, ".extra-headers.json");
if (cookie) {
  writeFileSync(headersFile, JSON.stringify({ Cookie: cookie }));
  process.on("exit", () => rmSync(headersFile, { force: true }));
}

function runLighthouse(url, file) {
  const result = spawnSync(
    "npx",
    [
      "--yes",
      LIGHTHOUSE,
      `"${url}"`,
      "--only-categories=performance,accessibility",
      "--output=json",
      `--output-path="${file}"`,
      "--quiet",
      '--chrome-flags="--headless=new"',
      ...(cookie ? [`--extra-headers="${headersFile}"`] : []),
    ],
    { shell: true, stdio: ["ignore", "ignore", "inherit"] },
  );
  if (result.status !== 0) {
    throw new Error(`lighthouse 실패 (${url}, 종료 코드 ${result.status})`);
  }
  return JSON.parse(readFileSync(file, "utf8"));
}

/** 접근성 점수에 들어가는 항목 중 통과하지 못한 것 */
function failedAccessibilityAudits(report) {
  return report.categories.accessibility.auditRefs
    .filter((ref) => ref.weight > 0)
    .map((ref) => report.audits[ref.id])
    .filter((audit) => audit.score !== null && audit.score < 1)
    .map((audit) => {
      const items = audit.details?.items ?? [];
      const nodes = items.map((item) => item.node?.snippet ?? item.node?.selector).filter(Boolean).slice(0, 3);
      return { id: audit.id, title: audit.title, nodes, count: items.length };
    });
}

function lcpElement(report) {
  const items = report.audits["largest-contentful-paint-element"]?.details?.items ?? [];
  const table = items.find((item) => item.type === "table") ?? items[0];
  const node = table?.items?.[0]?.node;
  return node ? (node.snippet ?? node.selector) : "(없음)";
}

const median = (values) => [...values].sort((a, b) => a - b)[Math.floor(values.length / 2)];
const slug = (path) => path.replace(/[^A-Za-z0-9]+/g, "_").replace(/^_|_$/g, "") || "home";

let failed = false;
console.log(`Lighthouse ${LIGHTHOUSE} · 모바일 · 경로마다 ${runs}회 · ${baseUrl}${cookie ? " · 로그인 쿠키 사용" : ""}\n`);

for (const path of paths) {
  const url = new URL(path, baseUrl).toString();
  const reports = [];
  for (let i = 1; i <= runs; i++) {
    reports.push(runLighthouse(url, join(reportDir, `${slug(path)}-${i}.json`)));
  }
  const lcps = reports.map((r) => r.audits["largest-contentful-paint"].numericValue);
  const lcp = median(lcps);
  const typical = reports[lcps.indexOf(lcp)];
  const perf = Math.round(typical.categories.performance.score * 100);
  const a11y = Math.round(typical.categories.accessibility.score * 100);
  const a11yFailures = failedAccessibilityAudits(typical);
  const ok = lcp <= LCP_BUDGET_MS && a11yFailures.length === 0;
  failed ||= !ok;

  console.log(`${ok ? "✓" : "✗"} ${path}`);
  console.log(`  LCP ${Math.round(lcp)}ms (각 회: ${lcps.map((v) => Math.round(v)).join(", ")}) · 성능 ${perf} · 접근성 ${a11y}`);
  console.log(`  LCP 요소: ${lcpElement(typical)}`);
  for (const audit of a11yFailures) {
    console.log(`  접근성 실패: ${audit.id} — ${audit.title} (${audit.count}곳)`);
    for (const node of audit.nodes) console.log(`    ${node}`);
  }
  console.log();
}

console.log(`기준: LCP ${LCP_BUDGET_MS}ms 이하, 실패한 접근성 항목 0개. 전체 보고서: ${reportDir}`);
process.exit(failed ? 1 : 0);
