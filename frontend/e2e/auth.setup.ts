import { test as setup } from "@playwright/test";

import { loginWithTestAccount } from "./support/login";

const STATE = "e2e/.auth/user.json";

/** 한 번 로그인해 쿠키를 저장한다. 로그인이 필요한 테스트는 이 상태를 재사용해 매번 로그인하지 않는다. */
setup("테스트 계정으로 로그인", async ({ page }) => {
  await page.goto("/login");
  await loginWithTestAccount(page);
  await page.context().storageState({ path: STATE });
});
