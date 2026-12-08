/**
 * 검색 화면이 쓰는 백엔드 응답 타입 (FR-SRC-01~04). 백엔드 DTO와 같은 모양으로 둔다.
 */

/** ResPageDTO */
export type Page<T> = {
  items: T[];
  page: number;
  size: number;
  hasNext: boolean;
};

/** ResProductCardDTO. 가격·이미지·용량은 없을 수 있다 */
export type ProductCard = {
  id: number;
  name: string;
  brandName: string;
  categoryCode: string;
  imageUrl: string | null;
  price: number | null;
  volume: string | null;
  /** 전성분 등 궁합 판단에 필요한 정보가 충분한지 (false면 "데이터 부족" 표시) */
  dataSufficient: boolean;
};

/** ResSearchDTO.Ingredient */
export type SearchIngredient = {
  id: number;
  standardName: string;
  /** 별칭으로 찾았을 때 그 별칭 → "'○○'(으)로 검색한 성분이에요" */
  matchedAlias: string | null;
  productCount: number;
  /** 일반적 특성 설명. 화면은 한 줄로 줄여 보여준다 */
  description: string | null;
};

/** ResSearchDTO */
export type SearchResult = {
  query: string;
  products: Page<ProductCard>;
  /** 첫 페이지에서만 채워진다 */
  ingredients: SearchIngredient[];
  /** 상품·성분이 모두 없을 때 대신 보여줄 인기 상품 (FR-SRC-03) */
  suggestions: ProductCard[];
};

/** ResAutocompleteDTO (종류마다 최대 5개) */
export type Autocomplete = {
  products: { id: number; name: string; brandName: string }[];
  brands: { id: number; name: string }[];
  ingredients: {
    id: number;
    standardName: string;
    matchedAlias: string | null;
  }[];
};

/** ResCategoryDTO */
export type Category = { code: string; name: string };

/** ResBrandDTO */
export type Brand = { id: number; name: string; productCount: number };

export type ProductSort = "POPULAR" | "LATEST" | "PRICE_ASC" | "PRICE_DESC";

export type PreferenceType = "PREFERRED" | "AVOIDED";

/** ResIngredientPreferencesDTO */
export type IngredientPreferences = {
  preferred: PreferenceGroup;
  avoided: PreferenceGroup;
};

type PreferenceGroup = {
  limit: number;
  items: { ingredientId: number; standardName: string; createdAt: string }[];
};

/**
 * 내 선호·기피 성분을 불러온 결과.
 * - member: 회원. preferences로 강조하고 추가 버튼을 쓴다
 * - guest: 비회원·로그인 만료(401). 로그인 안내를 띄운다
 * - unavailable: 회원일 수 있지만 불러오지 못함(5xx·연결 실패). 로그인 안내를 띄우지 않는다
 *   (로그인한 사람에게 "로그인하세요"를 띄우면, 누르는 순간 로그인 화면이 다시 원래 화면으로 돌려보내 맴돈다)
 */
export type PreferenceState =
  | { kind: "member"; preferences: IngredientPreferences }
  | { kind: "guest" }
  | { kind: "unavailable" };
