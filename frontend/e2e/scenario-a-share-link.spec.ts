import { expect, test } from "@playwright/test";

import { listProducts } from "./support/catalog";
import { GUEST } from "./support/guest";
import { loginWithTestAccount } from "./support/login";

/**
 * 시나리오 A (김하린): 친구가 공유한 제품 링크로 들어와, 로그인 없이 상세를 보고
 * 궁합을 확인한 뒤 제품을 저장한다. (FR-PRD, FR-CMP-03, FR-BMK)
 */
test.describe("시나리오 A: 공유 링크로 들어와 궁합 확인", () => {
  test.describe("비로그인", () => {
    test.use({ storageState: GUEST });

    test("제품 상세는 로그인 없이 보이고, 궁합 보기를 누르면 피부 프로필 입력으로 이어진다", async ({ page, request }) => {
      const [product] = await listProducts(request, 1);

      await page.goto(`/products/${product.id}`);
      await expect(page.getByRole("heading", { level: 1, name: product.name })).toBeVisible();
      await expect(page.getByRole("region", { name: "전성분" })).toBeVisible();
      await expect(page.getByText("피부 반응은 사람마다 다를 수 있어요")).toBeVisible();

      // 비회원은 피부 프로필부터 입력하고, 마치면 궁합 화면으로 돌아오도록 next를 들고 간다
      await page.getByRole("link", { name: "내 피부와 궁합 보기" }).click();
      await expect(page).toHaveURL(`/onboarding/skin-profile?next=${encodeURIComponent(`/products/${product.id}/compat`)}`);
      await expect(page.getByRole("heading", { level: 1, name: "피부 타입을 알려주세요" })).toBeVisible();
      await expect(page.getByRole("button", { name: "다음" })).toBeDisabled();
      // 라디오는 화면에서 감추고 카드 전체를 누르게 되어 있어, 사용자처럼 카드의 글자를 누른다
      await page.getByText("복합성", { exact: true }).click();
      await expect(page.getByRole("radio", { name: /^복합성/ })).toBeChecked();
      await expect(page.getByRole("button", { name: "다음" })).toBeEnabled();
    });

    test("이미 회원이면 상세에서 로그인한 뒤 궁합 결과로 바로 간다", async ({ page, request }) => {
      const [product] = await listProducts(request, 1);

      await page.goto(`/products/${product.id}`);
      await page
        .getByRole("region", { name: "내 피부에는 잘 맞을까요?" })
        .getByRole("link", { name: "로그인", exact: true })
        .click();
      await expect(page).toHaveURL(/\/login\?next=/);

      await loginWithTestAccount(page);
      await expect(page).toHaveURL(`/products/${product.id}/compat`);
      await expect(page.getByRole("heading", { level: 1 })).toBeVisible();
      await expect(page.getByRole("button", { name: "결과 카드로 공유하기" })).toBeVisible();
      await expect(page.getByText("피부 반응은 개인마다 다를 수 있습니다")).toBeVisible();
    });
  });

  test("제품을 저장하면 저장 탭에 나오고, 저장 탭에서 해제할 수 있다", async ({ page, request }) => {
    const [product] = await listProducts(request, 1);

    await page.goto(`/products/${product.id}`);
    await expect(page.getByRole("region", { name: "내 피부와의 궁합" })).toBeVisible();

    // 이전 실행이 중간에 실패해 저장된 채로 남아 있으면 먼저 해제해 처음 상태로 맞춘다
    const unsave = page.getByRole("button", { name: "저장 해제" });
    if (await unsave.isVisible()) {
      await unsave.click();
      await expect(page.getByRole("button", { name: "저장하기" })).toBeVisible();
    }

    await page.getByRole("button", { name: "저장하기" }).click();
    await expect(page.getByRole("button", { name: "저장 해제" })).toHaveAttribute("aria-pressed", "true");

    await page.goto("/saved");
    const savedItem = page.getByRole("main").getByRole("heading", { name: product.name });
    await expect(savedItem).toBeVisible();

    await page.getByRole("button", { name: `${product.name} 저장 해제` }).click();
    await expect(savedItem).toBeHidden();
  });
});
