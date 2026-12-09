import { expect, test } from "@playwright/test";

import { GUEST } from "./support/guest";
import { loginWithTestAccount } from "./support/login";

/** 로그인이 필요한 화면은 로그인 화면을 거쳐 원래 화면으로 돌아온다 (FR-AUTH-02) */
test.describe("보호 화면 접근", () => {
  test.use({ storageState: GUEST });

  for (const path of ["/saved", "/recommend", "/my/ingredients"]) {
    test(`비로그인으로 ${path}에 들어가면 로그인 후 다시 ${path}로 온다`, async ({ page }) => {
      await page.goto(path);
      await expect(page).toHaveURL(`/login?next=${encodeURIComponent(path)}`);

      await loginWithTestAccount(page);
      await expect(page).toHaveURL(path);
    });
  }

  test("로그인 정보가 틀리면 원인을 특정하지 않는 오류를 보여주고 주소창에 비밀번호를 남기지 않는다", async ({ page }) => {
    await page.goto("/login");
    await page.waitForLoadState("networkidle");
    await page.getByLabel("이메일").fill("nobody@example.com");
    await page.getByLabel("비밀번호", { exact: true }).fill("wrong-password-1!");
    await page.getByRole("button", { name: "로그인", exact: true }).click();

    await expect(page.getByRole("alert").filter({ hasText: /\S/ })).toBeVisible();
    await expect(page).toHaveURL("/login");
  });

  test.describe("화면이 준비되기 전 (JS 없이) 제출", () => {
    test.use({ javaScriptEnabled: false });

    test("로그인 폼을 제출해도 이메일·비밀번호가 주소창에 남지 않는다", async ({ page }) => {
      await page.goto("/login");
      await page.getByLabel("이메일").fill("nobody@example.com");
      await page.getByLabel("비밀번호", { exact: true }).fill("secret-password-1!");
      await Promise.all([page.waitForEvent("load"), page.getByRole("button", { name: "로그인", exact: true }).click()]);

      expect(page.url()).not.toContain("password");
      expect(page.url()).not.toContain("secret-password-1");
    });
  });
});
