import { expect, test, type Page } from "@playwright/test";

/**
 * 시나리오 B (이서연): 유행하는 성분이 진짜인지 확인한다.
 * 트렌드 순위와 산정 기준 → 성분 상세 → 제품 상세의 리뷰 분석 범위 → 제품 비교. (FR-TRD, FR-ING, FR-REV, FR-CMP)
 */
test.describe("시나리오 B: 트렌드 성분 확인 후 비교", () => {
  test("트렌드 순위가 있으면 순위 산정 기준을 공개한다", async ({ page }) => {
    await page.goto("/?tab=ingredients");
    await expect(page.getByRole("heading", { level: 1 })).toBeVisible();

    // 순위는 매주 네이버 검색량을 모아 만든다. 아직 한 번도 집계하지 않은 DB에서는 확인할 수 없다
    const empty = page.getByRole("heading", { name: "아직 이번 주 순위가 없어요" });
    test.skip(await empty.isVisible(), "이번 주 트렌드 순위가 아직 없다 (주간 집계 전)");

    await page.getByRole("button", { name: "순위 산정 기준 보기" }).click();
    await expect(page.getByRole("dialog", { name: "순위 산정 기준" })).toBeVisible();
  });

  test("성분을 검색해 들어간 제품 두 개를 비교 목록에 담아 나란히 본다", async ({ page }) => {
    await clearCompareList(page);

    // 별칭(히알루론산)으로 검색해도 표준 성분명으로 찾아준다
    await page.goto("/search");
    await page.waitForLoadState("networkidle");
    await page.getByRole("combobox", { name: "제품, 브랜드, 성분 검색" }).fill("히알루론산");
    await page.getByRole("option", { name: /^성분 하이알루로닉애씨드/ }).click();
    await expect(page).toHaveURL(/\/ingredients\/\d+$/);
    await expect(page.getByRole("heading", { level: 1, name: "하이알루로닉애씨드" })).toBeVisible();

    const products = page.getByRole("region", { name: /이 성분이 들어간 제품/ }).getByRole("link");
    await expect(products.nth(1)).toBeVisible();
    const ingredientUrl = page.url();

    const first = await addToCompareFromList(page, products.nth(0));
    await page.goto(ingredientUrl);
    const second = await addToCompareFromList(page, products.nth(1));

    await page.getByRole("link", { name: "비교 보기 (2/3)" }).click();
    await expect(page).toHaveURL(/\/compare(\?|$)/);
    await expect(page.getByRole("button", { name: `${first} 비교에서 빼기` })).toBeVisible();
    await expect(page.getByRole("button", { name: `${second} 비교에서 빼기` })).toBeVisible();

    await clearCompareList(page);
  });
});

/** 성분 상세의 제품 목록에서 제품을 열어 비교 목록에 담고, 제품명을 돌려준다 */
async function addToCompareFromList(page: Page, link: ReturnType<Page["getByRole"]>): Promise<string> {
  await link.click();
  await expect(page).toHaveURL(/\/products\/\d+$/);
  const name = (await page.getByRole("heading", { level: 1 }).innerText()).trim();

  // 리뷰 요약은 몇 건을 언제 분석했는지(분석 범위)를 함께 보여주고 (FR-REV-05),
  // 분석한 리뷰가 적으면 요약 대신 표본이 적다고 알린다 (FR-REV-06)
  const summary = page.getByRole("region", { name: "리뷰 AI 요약" });
  await expect(summary.getByText(/^리뷰 [\d,]+건 · |^리뷰가 아직 적어요$/)).toBeVisible();

  await page.getByRole("button", { name: "비교에 담기" }).click();
  await expect(page.getByRole("link", { name: /^비교 보기 \(\d\/3\)$/ })).toBeVisible();
  return name;
}

/** 이전 실행이 남긴 비교 목록을 비운다. 테스트 계정의 비교 목록은 테스트 밖에서 쓰지 않는다 */
async function clearCompareList(page: Page) {
  await page.goto("/compare");
  const remove = page.getByRole("button", { name: / 비교에서 빼기$/ });
  await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
  while ((await remove.count()) > 0) {
    const before = await remove.count();
    await remove.first().click();
    await expect(remove).toHaveCount(before - 1);
  }
  await expect(page.getByRole("heading", { level: 1, name: "비교할 제품이 없어요" })).toBeVisible();
}
