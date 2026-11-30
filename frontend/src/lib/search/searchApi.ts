import "client-only";

import { clientApi } from "@/lib/api/client";

import { searchApiPath, type SearchParams } from "./params";
import type {
  Autocomplete,
  Brand,
  Category,
  IngredientPreferences,
  PreferenceType,
  SearchResult,
} from "./types";

const PREFERENCES_PATH = "/api/users/me/ingredient-preferences";

/**
 * 브라우저에서 부르는 검색 관련 API. 서버 컴포넌트는 serverApi와 searchApiPath를 쓴다.
 * signal을 넘기면 새 입력이 들어왔을 때 이전 요청을 취소할 수 있다 (자동완성).
 */
export const searchApi = {
  search: (params: SearchParams, page: number, signal?: AbortSignal) =>
    clientApi.get<SearchResult>(searchApiPath(params, page), { signal }),

  autocomplete: (q: string, signal?: AbortSignal) =>
    clientApi.get<Autocomplete>(`/api/search/autocomplete?q=${encodeURIComponent(q)}`, { signal }),

  categories: () => clientApi.get<Category[]>("/api/categories"),

  brands: () => clientApi.get<Brand[]>("/api/brands"),

  /** 내 선호·기피 성분 (로그인 필요) */
  preferences: () => clientApi.get<IngredientPreferences>(PREFERENCES_PATH),

  /** 선호·기피 성분 등록. 바뀐 목록을 돌려준다 */
  addPreference: (ingredientId: number, type: PreferenceType) =>
    clientApi.put<IngredientPreferences>(`${PREFERENCES_PATH}/${ingredientId}`, { type }),
};
