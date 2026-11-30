/** 화면 표시용 숫자 형식 */

const NUMBER = new Intl.NumberFormat("ko-KR");

/** 21000 → "21,000원". 가격을 모르면 null (화면은 "가격 정보 없음") */
export function formatPrice(price: number | null | undefined): string | null {
  return price === null || price === undefined ? null : `${NUMBER.format(price)}원`;
}

/** 1234 → "1,234" */
export function formatCount(count: number): string {
  return NUMBER.format(count);
}
