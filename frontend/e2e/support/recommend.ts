import { expect, type Page } from "@playwright/test";

const EXCLUDED_BY_AVOIDED = /기피 성분이 포함된 제품 (\d+)개를 제외했어요/;

/** 추천 화면에서 지금 프로필로 다시 추천받고, 새 결과가 그려질 때까지 기다린다 */
export async function recommendAgain(page: Page) {
  await page.goto("/recommend");
  const done = page.waitForResponse(
    (res) => res.url().includes("/api/users/me/recommendations") && res.request().method() === "POST",
  );
  await page.getByRole("button", { name: "다시 추천받기" }).click();
  expect((await done).ok(), "추천 요청이 성공해야 한다").toBeTruthy();
  // 성공하면 화면을 서버에서 다시 그린다. 프로필이 바뀌었다는 안내가 사라지고 추천 목록이 보이면 끝
  await expect(page.getByRole("status").filter({ hasText: "다시 추천받기" })).toHaveCount(0);
  await expect(page.getByRole("list", { name: "추천 제품" })).toBeVisible();
}

/** 추천 화면의 "기피 성분이 포함된 제품 N개를 제외했어요"의 N. 안내가 없으면 0 */
export async function excludedByAvoidedCount(page: Page): Promise<number> {
  const notice = page.getByRole("region", { name: "추천에서 제외한 제품" }).getByText(EXCLUDED_BY_AVOIDED);
  if ((await notice.count()) === 0) return 0;
  const match = EXCLUDED_BY_AVOIDED.exec(await notice.innerText());
  return match ? Number(match[1]) : 0;
}
