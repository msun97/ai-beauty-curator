import type { NextConfig } from "next";

const API_BASE_URL = process.env.API_BASE_URL ?? "http://localhost:8090";

// 모든 응답에 붙이는 보안 헤더.
// 전체 CSP(script-src)는 Next.js 인라인 스크립트에 nonce가 필요하고, 그러면 미리 렌더링한 화면을 쓸 수 없어 아직 넣지 않는다.
// 대신 스크립트와 상관없는 지시어만 둔다: 다른 사이트가 iframe으로 감싸 클릭을 가로채지 못하게(frame-ancestors) 하고,
// <base>·<object> 삽입을 막는다.
const SECURITY_HEADERS = [
  { key: "Content-Security-Policy", value: "frame-ancestors 'none'; base-uri 'self'; object-src 'none'" },
  { key: "X-Frame-Options", value: "DENY" }, // frame-ancestors를 모르는 오래된 브라우저용
  { key: "X-Content-Type-Options", value: "nosniff" },
  // 다른 사이트로 이동할 때 주소의 경로·쿼리(검색어 등)를 보내지 않는다. 재설정 화면은 페이지에서 no-referrer로 더 좁힌다
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=(), payment=()" },
  // HTTPS로 한 번 접속한 브라우저는 1년 동안 http로 접속하지 않는다 (http://localhost에서는 브라우저가 무시)
  { key: "Strict-Transport-Security", value: "max-age=31536000" },
];

const nextConfig: NextConfig = {
  // 브라우저는 Next.js 도메인으로만 요청하고 /api/** 는 백엔드로 전달한다.
  // 인증 쿠키가 프론트엔드 도메인의 first-party 쿠키가 되도록 하기 위함 (ADR-004).
  async rewrites() {
    return [{ source: "/api/:path*", destination: `${API_BASE_URL}/api/:path*` }];
  },
  // 서비스 워커는 늘 새로 받게 해 고친 내용이 바로 퍼지게 하고, 같은 도메인 스크립트만 쓰게 한다 (NFR-UX-05)
  async headers() {
    return [
      {
        source: "/:path*",
        headers: SECURITY_HEADERS,
      },
      {
        source: "/sw.js",
        headers: [
          { key: "Content-Type", value: "application/javascript; charset=utf-8" },
          { key: "Cache-Control", value: "no-cache, no-store, must-revalidate" },
          { key: "Content-Security-Policy", value: "default-src 'self'; script-src 'self'" },
        ],
      },
    ];
  },
  cacheComponents: true,
  partialPrefetching: true,
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
