import { expect, test, type Page } from "@playwright/test";

import { excludedByAvoidedCount, recommendAgain } from "./support/recommend";

/**
 * 시나리오 C (박지수): 기피 성분을 등록하면 추천에서 빠지고, 제품 상세에서는 배지로 알려준다.
 * 성분은 별칭(영문명)으로 검색해도 표준 성분으로 등록된다. (FR-PRF-03, FR-ING-02, FR-REC-04, FR-CMP-03)
 */
const ALIAS = "Butylene Glycol";
const STANDARD_NAME = "부틸렌글라이콜";

test.describe("시나리오 C: 기피 성분 등록과 추천 제외", () => {
  test.beforeEach(async ({ page }) => {
    await removeAvoided(page);
  });

  test.afterEach(async ({ page }) => {
    // 테스트 계정을 원래 상태로 돌려놓는다 (기피 성분 빼고, 추천도 그 기준으로 다시)
    await removeAvoided(page);
    await recommendAgain(page);
  });

  test("별칭으로 기피 성분을 등록하면 추천에서 그 성분이 든 제품을 더 제외한다", async ({ page }) => {
    await recommendAgain(page);
    const before = await excludedByAvoidedCount(page);

    await page.goto("/my/ingredients");
    await page.getByRole("searchbox", { name: "성분 검색" }).fill(ALIAS);
    await page.getByRole("button", { name: `${STANDARD_NAME} '${ALIAS}'(으)로 찾은 성분 추가` }).click();
    await expect(page.getByRole("button", { name: `${STANDARD_NAME} 빼기` })).toBeVisible();

    await recommendAgain(page);
    expect(await excludedByAvoidedCount(page)).toBeGreaterThan(before);
  });

  test("기피 성분이 든 제품 상세에는 기피 성분 포함 배지와 그 성분 이름이 보인다", async ({ page }) => {
    await page.goto("/my/ingredients");
    await page.getByRole("searchbox", { name: "성분 검색" }).fill(ALIAS);
    await page.getByRole("button", { name: `${STANDARD_NAME} '${ALIAS}'(으)로 찾은 성분 추가` }).click();
    await expect(page.getByRole("button", { name: `${STANDARD_NAME} 빼기` })).toBeVisible();

    // 성분 상세의 "이 성분이 들어간 제품"에서 하나를 연다
    await page.goto("/search");
    await page.waitForLoadState("networkidle");
    await page.getByRole("combobox", { name: "제품, 브랜드, 성분 검색" }).fill(STANDARD_NAME);
    await page.getByRole("option", { name: new RegExp(`^성분 ${STANDARD_NAME}( |$)`) }).click();
    await expect(page).toHaveURL(/\/ingredients\/\d+$/);
    await page.getByRole("region", { name: /이 성분이 들어간 제품/ }).getByRole("link").first().click();
    await expect(page).toHaveURL(/\/products\/\d+$/);

    const compat = page.getByRole("region", { name: "내 피부와의 궁합" });
    await expect(compat.getByText("기피 성분 포함")).toBeVisible();
    await expect(compat.getByText(new RegExp(`기피 성분 .*${STANDARD_NAME}`))).toBeVisible();
    // 판단이 정보 기반 참고라는 안내도 함께 있어야 한다
    await expect(page.getByText("피부 반응은 사람마다 다를 수 있어요")).toBeVisible();
  });
});

/** 기피 성분 목록에 테스트용 성분이 남아 있으면 뺀다 */
async function removeAvoided(page: Page) {
  await page.goto("/my/ingredients");
  await expect(page.getByRole("tab", { name: /^기피 성분/ })).toBeVisible();
  const remove = page.getByRole("button", { name: `${STANDARD_NAME} 빼기` });
  await page.waitForLoadState("networkidle");
  if (await remove.isVisible()) {
    await remove.click();
    await expect(remove).toBeHidden();
  }
}
