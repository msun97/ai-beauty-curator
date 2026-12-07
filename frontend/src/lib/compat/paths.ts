/** 궁합 상세 화면 (로그인 필요, 비회원은 화면에서 로그인으로 보낸다) */
export function compatPath(productId: number): string {
  return `/products/${productId}/compat`;
}
