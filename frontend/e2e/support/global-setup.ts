/** 테스트 전에 E2E 백엔드가 떠 있는지 확인해, 화면마다 알 수 없는 오류로 깨지는 대신 원인을 바로 알려준다. */
export default async function globalSetup() {
  const apiPort = process.env.E2E_API_PORT ?? "8091";
  const url = `http://localhost:${apiPort}/api/products?size=1`;
  try {
    const res = await fetch(url, { signal: AbortSignal.timeout(5_000) });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
  } catch (e) {
    throw new Error(`E2E 백엔드(${url})에 연결할 수 없습니다. 먼저 ./backend/scripts/run-e2e.sh를 실행해 주세요. (${String(e)})`);
  }
}
