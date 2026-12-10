/** 서비스 기본 정보. 화면 문구·메타데이터에서 함께 쓴다. */
export const SITE = {
  name: "pickly",
  tagline: "요즘 뜨는 그 제품, 내 피부에도 맞을까?",
  description:
    "지금 관심이 빠르게 늘고 있는 제품과 성분이 내 피부 타입과 고민에 맞는지, 왜 맞는지까지 알려주는 뷰티 큐레이션 서비스",
} as const;

/**
 * 공유 미리보기 공통값. 페이지에서 openGraph를 지정하면 루트 설정이 통째로 바뀌므로 페이지마다 이 값을 펼쳐 넣는다.
 */
export const OPEN_GRAPH_BASE = { siteName: SITE.name, locale: "ko_KR", type: "website" } as const;

const LOCAL_URL = "http://localhost:3100";

/** 환경 변수 (process.env 또는 테스트용 객체) */
type SiteEnv = Record<string, string | undefined>;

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

/**
 * 공유 카드에 찍을 서비스 주소 (호스트만, 예: "pickly.example.com"). 이미지로 퍼진 카드를 본 사람이 찾아올 수 있게 한다.
 * 실제 배포 주소(SITE_URL, Vercel 운영 주소)일 때만 돌려주고, 배포별 주소·로컬 주소면 null (카드에 넣지 않는다).
 */
export function publicSiteHost(env: SiteEnv = process.env): string | null {
  const candidates = [
    env.SITE_URL,
    env.VERCEL_PROJECT_PRODUCTION_URL && `https://${env.VERCEL_PROJECT_PRODUCTION_URL}`,
  ];
  for (const candidate of candidates) {
    if (!candidate) continue;
    try {
      const url = new URL(candidate);
      if (url.protocol === "https:" || url.protocol === "http:") return url.host;
    } catch {
      // 다음 후보
    }
  }
  return null;
}
