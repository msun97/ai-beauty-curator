/** 서비스 기본 정보. 화면 문구·메타데이터에서 함께 쓴다. */
export const SITE = {
  name: "pickly",
  tagline: "요즘 뜨는 그 제품, 내 피부에도 맞을까?",
  description:
    "지금 관심이 빠르게 늘고 있는 제품과 성분이 내 피부 타입과 고민에 맞는지, 왜 맞는지까지 알려주는 뷰티 큐레이션 서비스",
} as const;

const LOCAL_URL = "http://localhost:3100";

type SiteEnv = Partial<Record<"SITE_URL" | "VERCEL_PROJECT_PRODUCTION_URL" | "VERCEL_URL", string>>;

/**
 * 사이트 주소 (공유 미리보기 이미지·링크를 전체 주소로 만들 때 쓴다 - metadataBase).
 * 1) SITE_URL (배포 때 실제 주소로 설정, 8주차)
 * 2) Vercel이 자동으로 넣는 운영 주소 → 배포별 주소
 * 3) 로컬 개발 주소
 * 잘못된 값이면 다음 후보로 넘어간다.
 */
export function resolveSiteUrl(env: SiteEnv = process.env): URL {
  const candidates = [
    env.SITE_URL,
    env.VERCEL_PROJECT_PRODUCTION_URL && `https://${env.VERCEL_PROJECT_PRODUCTION_URL}`,
    env.VERCEL_URL && `https://${env.VERCEL_URL}`,
  ];
  for (const candidate of candidates) {
    if (!candidate) continue;
    try {
      const url = new URL(candidate);
      if (url.protocol === "https:" || url.protocol === "http:") return url;
    } catch {
      // 다음 후보
    }
  }
  return new URL(LOCAL_URL);
}
