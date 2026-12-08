import type { NextConfig } from "next";

const API_BASE_URL = process.env.API_BASE_URL ?? "http://localhost:8090";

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
