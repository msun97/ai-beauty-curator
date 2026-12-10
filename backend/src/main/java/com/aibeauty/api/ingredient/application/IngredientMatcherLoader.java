package com.aibeauty.api.ingredient.application;

import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.aibeauty.api.ingredient.domain.IngredientMatcher;

/** 표준 성분명·별칭을 DB에서 읽어 전성분 매칭기를 만든다 (관리자 상품 등록용). 상품 파일 반영(ProductSeedImporter)과 같은 기준이다 */
@Component
public class IngredientMatcherLoader {

	private final JdbcTemplate jdbc;

	public IngredientMatcherLoader(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public IngredientMatcher load() {
		Map<String, Long> standard = new HashMap<>();
		jdbc.query("SELECT id, standard_name FROM ingredients",
				rs -> {
					standard.put(rs.getString("standard_name"), rs.getLong("id"));
				});
		Map<String, Long> aliases = new HashMap<>();
		jdbc.query("SELECT ingredient_id, normalized_alias FROM ingredient_aliases",
				rs -> {
					aliases.put(rs.getString("normalized_alias"), rs.getLong("ingredient_id"));
				});
		return new IngredientMatcher(standard, aliases);
	}
}
