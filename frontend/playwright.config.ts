import { defineConfig, devices } from "@playwright/test";

/**
 * 핵심 사용자 시나리오 E2E 테스트.
 *
 * 평소 개발 서버(3100 ↔ 8090)와 겹치지 않게 E2E 전용 포트를 쓴다.
 * - 백엔드(8091): backend/scripts/run-e2e.sh로 먼저 띄운다 (횟수 제한 끔, 메일은 로그로만, 3200만 허용)
 * - 프론트(3200): webServer가 8091을 바라보게 띄우고, 이미 떠 있으면 그대로 쓴다
 */
const PORT = Number(process.env.E2E_WEB_PORT ?? 3200);
const API_PORT = Number(process.env.E2E_API_PORT ?? 8091);

export default defineConfig({
  testDir: "e2e",
  globalSetup: "./e2e/support/global-setup.ts",
  fullyParallel: false, // 같은 테스트 계정의 기피 성분·북마크를 바꾸므로 순서대로 실행한다
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [["github"], ["html", { open: "never" }]] : "list",
  timeout: 60_000,
  // dev 서버는 화면을 처음 열 때 컴파일하느라 10초 넘게 걸리기도 한다
  expect: { timeout: 20_000 },
  use: {
    baseURL: `http://localhost:${PORT}`,
    locale: "ko-KR",
    timezoneId: "Asia/Seoul",
    trace: "on-first-retry",
    screenshot: "only-on-failure",
  },
  projects: [
    { name: "setup", testMatch: /.*\.setup\.ts/ },
    {
      name: "mobile",
      use: { ...devices["Pixel 7"], storageState: "e2e/.auth/user.json" },
      dependencies: ["setup"],
    },
  ],
  webServer: {
    command: `npx next dev -p ${PORT}`,
    env: { API_BASE_URL: `http://localhost:${API_PORT}` },
    url: `http://localhost:${PORT}`,
    reuseExistingServer: true,
    timeout: 120_000,
  },
});
