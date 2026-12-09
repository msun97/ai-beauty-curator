/** 추천 탭 주소. 카테고리는 주소(?category=SERUM)에 둬서 뒤로 가기·새로 고침해도 같은 카테고리가 보인다 */
export function recommendPath(category: string | null): string {
  return category ? `/recommend?category=${encodeURIComponent(category)}` : "/recommend";
}
