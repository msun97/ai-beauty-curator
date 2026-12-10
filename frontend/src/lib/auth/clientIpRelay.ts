/**
 * 요청 횟수 제한용 사용자 IP 중계 (FIX-009).
 *
 * 브라우저의 /api/** 요청은 이 서버(Vercel)를 거쳐 백엔드로 간다. 백엔드는 IP마다 로그인·가입 시도 횟수를 세는데,
 * 그대로 넘기면 백엔드가 보는 상대는 Vercel 서버라 모든 사용자가 한 IP로 묶여 함께 제한된다.
 * 그래서 횟수를 세는 경로만 proxy가 가로채, 사용자 IP와 백엔드와 나눠 가진 비밀값을 헤더에 담아 넘긴다.
 * 백엔드는 비밀값이 맞을 때만 이 IP를 믿는다 (ClientIpResolver).
 *
 * 사용자 IP: Vercel은 들어온 X-Forwarded-For·X-Real-IP를 지우고 실제 접속 주소로 다시 쓰므로 꾸밀 수 없다.
 * (로컬 next dev에는 이런 앞단이 없지만, 로컬은 비밀값을 비워 이 기능을 끈다)
 */

export const RELAY_SECRET_HEADER = "x-relay-secret";
export const RELAY_CLIENT_IP_HEADER = "x-relay-client-ip";

/**
 * 백엔드가 IP 기준으로 횟수를 세는 POST 경로 (백엔드 RateLimitFilter.RULES와 같게 유지).
 * proxy.ts의 config.matcher는 빌드 때 상수로만 읽히므로, 경로를 바꾸면 그쪽도 같이 바꾼다.
 */
export const RATE_LIMITED_PATHS = [
  "/api/auth/login",
  "/api/auth/signup",
  "/api/auth/oauth/google/signup",
  "/api/auth/email-verification/request",
  "/api/auth/email-verification/confirm",
  "/api/auth/password-reset/request",
  "/api/auth/password-reset/confirm",
] as const;

export function isRateLimitedPath(pathname: string): boolean {
  return (RATE_LIMITED_PATHS as readonly string[]).includes(pathname);
}

/** 요청한 사람의 IP. Vercel이 다시 쓴 X-Real-IP, 없으면 X-Forwarded-For의 첫 값 */
export function clientIp(headers: Headers): string | null {
  const realIp = headers.get("x-real-ip")?.trim();
  if (realIp) {
    return realIp;
  }
  const first = headers.get("x-forwarded-for")?.split(",")[0]?.trim();
  return first || null;
}

/**
 * 백엔드로 넘길 요청 헤더. 브라우저가 꾸며 보낸 중계 헤더는 항상 지우고,
 * 비밀값과 사용자 IP가 모두 있을 때만 새로 담는다.
 */
export function relayRequestHeaders(incoming: Headers, secret: string | undefined): Headers {
  const headers = new Headers(incoming);
  headers.delete(RELAY_SECRET_HEADER);
  headers.delete(RELAY_CLIENT_IP_HEADER);

  const ip = clientIp(incoming);
  const trimmedSecret = secret?.trim();
  if (trimmedSecret && ip) {
    headers.set(RELAY_SECRET_HEADER, trimmedSecret);
    headers.set(RELAY_CLIENT_IP_HEADER, ip);
  }
  return headers;
}
