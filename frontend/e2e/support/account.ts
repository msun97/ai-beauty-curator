import { readFileSync } from "node:fs";
import { resolve } from "node:path";

/**
 * E2E 테스트 계정.
 * 환경 변수 E2E_EMAIL / E2E_PASSWORD가 있으면 쓰고 (CI),
 * 없으면 backend/.env.local의 로컬 테스트 계정(LOCAL_ADMIN_*)을 읽는다. 이 계정은 로컬 DB에만 있다.
 */
export function testAccount(): { email: string; password: string } {
  const fromEnv = { email: process.env.E2E_EMAIL, password: process.env.E2E_PASSWORD };
  if (fromEnv.email && fromEnv.password) return { email: fromEnv.email, password: fromEnv.password };

  const local = readEnvFile(resolve(__dirname, "../../../backend/.env.local"));
  const email = local.LOCAL_ADMIN_EMAIL;
  const password = local.LOCAL_ADMIN_PASSWORD;
  if (!email || !password) {
    throw new Error("E2E 계정이 없습니다. E2E_EMAIL/E2E_PASSWORD를 주거나 backend/.env.local에 LOCAL_ADMIN_*를 넣어 주세요.");
  }
  return { email, password };
}

function readEnvFile(path: string): Record<string, string> {
  let text: string;
  try {
    text = readFileSync(path, "utf8");
  } catch {
    return {};
  }
  const values: Record<string, string> = {};
  for (const line of text.split(/\r?\n/)) {
    const match = /^\s*([A-Z0-9_]+)\s*=\s*(.*?)\s*$/.exec(line);
    if (match) values[match[1]] = match[2];
  }
  return values;
}
