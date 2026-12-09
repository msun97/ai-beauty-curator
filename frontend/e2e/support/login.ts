import { expect, type Page } from "@playwright/test";

import { testAccount } from "./account";

/**
 * 로그인 화면에서 테스트 계정으로 로그인한다. 이동할 화면은 호출한 쪽에서 확인한다.
 * 화면이 준비(hydration)되기 전에 누르면 브라우저 기본 제출이 되므로, 네트워크가 잠잠해질 때까지 기다린 뒤 입력한다.
 */
export async function loginWithTestAccount(page: Page) {
  const { email, password } = testAccount();
  await page.waitForLoadState("networkidle");
  await page.getByLabel("이메일").fill(email);
  await page.getByLabel("비밀번호", { exact: true }).fill(password);
  await page.getByRole("button", { name: "로그인", exact: true }).click();
  await expect(page).not.toHaveURL(/\/login/);
}
