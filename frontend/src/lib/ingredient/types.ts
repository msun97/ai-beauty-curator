/** 성분 상세 응답 (백엔드 ResIngredientDetailDTO, FR-ING-01) */
export type IngredientDetail = {
  id: number;
  standardName: string;
  /** 국제 화장품 성분명(영문). 없을 수 있다 */
  inciName: string | null;
  /** 표준명과 표기만 다른 이름은 뺀 다른 이름 목록 */
  aliases: string[];
  /** 일반적 특성. 화면에는 "개인 반응은 다를 수 있다"는 안내와 함께 표시한다 (FR-ING-03) */
  description: string | null;
  source: { name: string | null; url: string | null; verifiedAt: string | null };
  /** 이 성분이 들어간 상품 수 */
  productCount: number;
};
