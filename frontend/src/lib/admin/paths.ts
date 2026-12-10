export const ADMIN_PATH = "/admin";
export const ADMIN_PRODUCTS_PATH = "/admin/products";
export const ADMIN_NEW_PRODUCT_PATH = "/admin/products/new";
export const ADMIN_TRENDS_PATH = "/admin/trends";
export const ADMIN_REVIEWS_PATH = "/admin/reviews";

export function adminProductPath(productId: number): string {
  return `${ADMIN_PRODUCTS_PATH}/${productId}`;
}

/** 상단 탭 */
export const ADMIN_NAV = [
  { href: ADMIN_PRODUCTS_PATH, label: "상품" },
  { href: ADMIN_TRENDS_PATH, label: "트렌드" },
  { href: ADMIN_REVIEWS_PATH, label: "리뷰" },
] as const;
