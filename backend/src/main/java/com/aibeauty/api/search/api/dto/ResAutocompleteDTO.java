package com.aibeauty.api.search.api.dto;

import java.util.List;

/** 입력 중 자동완성 (FR-SRC-04). 종류마다 최대 5개 */
public record ResAutocompleteDTO(List<Product> products, List<Brand> brands, List<Ingredient> ingredients) {

	public record Product(long id, String name, String brandName) {
	}

	public record Brand(long id, String name) {
	}

	/**
	 * @param matchedAlias 별칭으로 찾았으면 그 별칭 (화면: "'○○'(으)로 찾은 성분이에요"). 표준명으로 찾았으면 null.
	 *        선호·기피 성분 등록(FR-PRF-02)도 이 id(표준 성분)로 등록한다
	 */
	public record Ingredient(long id, String standardName, String matchedAlias) {
	}
}
