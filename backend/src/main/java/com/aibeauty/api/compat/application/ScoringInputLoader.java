package com.aibeauty.api.compat.application;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.compat.domain.ProductFacts;
import com.aibeauty.api.compat.domain.ScoringProfile;
import com.aibeauty.api.product.domain.SkinType;

/**
 * 궁합 계산 입력을 DB에서 모은다. 추천은 상품 수십 개를 한 번에 계산하므로 상품 정보는 묶어서(쿼리 4번) 불러온다.
 * 피부 정보 동의 확인은 부르는 쪽(궁합·추천 API)이 먼저 한다 (FIX-013).
 */
@Component
public class ScoringInputLoader {

	private final NamedParameterJdbcTemplate jdbc;

	public ScoringInputLoader(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** 회원의 프로필 사본. 피부 프로필을 아직 입력하지 않았으면 비어 있다 */
	@Transactional(readOnly = true)
	public Optional<ScoringProfile> profile(long userId) {
		MapSqlParameterSource params = new MapSqlParameterSource("userId", userId);
		List<Object[]> rows = jdbc.query(
				"SELECT skin_type, is_sensitive, budget_min, budget_max FROM user_skin_profiles WHERE user_id = :userId",
				params, (rs, i) -> new Object[] { rs.getString("skin_type"), rs.getBoolean("is_sensitive"),
						rs.getObject("budget_min"), rs.getObject("budget_max") });
		if (rows.isEmpty()) {
			return Optional.empty();
		}
		Object[] row = rows.getFirst();

		Map<String, String> concerns = new LinkedHashMap<>();
		jdbc.query("""
				SELECT c.code, c.name FROM user_skin_concerns u JOIN skin_concerns c ON c.id = u.concern_id
				WHERE u.user_id = :userId ORDER BY c.display_order
				""", params, rs -> {
			concerns.put(rs.getString("code"), rs.getString("name"));
		});
		Map<Long, String> preferred = new LinkedHashMap<>();
		Map<Long, String> avoided = new LinkedHashMap<>();
		jdbc.query("""
				SELECT p.ingredient_id, p.preference_type, i.standard_name
				FROM user_ingredient_preferences p JOIN ingredients i ON i.id = p.ingredient_id
				WHERE p.user_id = :userId ORDER BY p.created_at, p.ingredient_id
				""", params, rs -> {
			Map<Long, String> target = "AVOIDED".equals(rs.getString("preference_type")) ? avoided : preferred;
			target.put(rs.getLong("ingredient_id"), rs.getString("standard_name"));
		});
		return Optional.of(new ScoringProfile(SkinType.valueOf((String) row[0]), (Boolean) row[1], concerns,
				(Integer) row[2], (Integer) row[3], preferred, avoided));
	}

	/**
	 * 추천 후보: 노출 중인 상품 ID (상품 ID 순). categoryId가 null이면 전체.
	 * 지금은 상품 수가 적어 전부 계산한다. 성능은 8주차 측정(NFR-PERF) 때 다시 본다.
	 */
	@Transactional(readOnly = true)
	public List<Long> candidateIds(Long categoryId) {
		return jdbc.queryForList("""
				SELECT id FROM products
				WHERE status = 'ACTIVE' AND (CAST(:categoryId AS bigint) IS NULL OR category_id = :categoryId)
				ORDER BY id
				""", new MapSqlParameterSource().addValue("categoryId", categoryId, java.sql.Types.BIGINT), Long.class);
	}

	/** 노출 중인 상품의 카테고리 ID (대안 추천의 기준). 없거나 숨긴 상품이면 비어 있다 */
	@Transactional(readOnly = true)
	public Optional<Long> categoryOf(long productId) {
		return jdbc.queryForList("SELECT category_id FROM products WHERE id = :id AND status = 'ACTIVE'",
				new MapSqlParameterSource("id", productId), Long.class).stream().findFirst();
	}

	/** "관심 없어요"를 누른 상품 ID (추천 제외 정책 - FR-REC-06) */
	@Transactional(readOnly = true)
	public Set<Long> notInterested(long userId) {
		return new HashSet<>(jdbc.queryForList(
				"SELECT product_id FROM recommendation_feedbacks WHERE user_id = :userId AND feedback = 'NOT_INTERESTED'",
				new MapSqlParameterSource("userId", userId), Long.class));
	}

	/**
	 * 피부 프로필이 마지막으로 바뀐 시각 (user_skin_profiles.updated_at). 프로필이 없으면 비어 있다.
	 * 선호·기피 성분을 등록하거나 뺄 때도 이 시각을 갱신한다 (IngredientPreferenceService).
	 */
	@Transactional(readOnly = true)
	public Optional<Instant> profileChangedAt(long userId) {
		List<Timestamp> rows = jdbc.queryForList("""
				SELECT updated_at FROM user_skin_profiles WHERE user_id = :userId
				""", new MapSqlParameterSource("userId", userId), Timestamp.class);
		return rows.isEmpty() || rows.getFirst() == null ? Optional.empty() : Optional.of(rows.getFirst().toInstant());
	}

	/** 상품 정보 (노출 중인 상품만). 요청한 순서를 지킨다 */
	@Transactional(readOnly = true)
	public Map<Long, ProductFacts> products(Collection<Long> productIds) {
		if (productIds.isEmpty()) {
			return Map.of();
		}
		MapSqlParameterSource params = new MapSqlParameterSource("ids", productIds);

		Map<Long, Integer> prices = new HashMap<>();
		Map<Long, Boolean> complete = new HashMap<>();
		jdbc.query("SELECT id, price, ingredient_status FROM products WHERE id IN (:ids) AND status = 'ACTIVE'", params,
				rs -> {
					prices.put(rs.getLong("id"), (Integer) rs.getObject("price"));
					complete.put(rs.getLong("id"), "COMPLETE".equals(rs.getString("ingredient_status")));
				});

		Map<Long, Set<SkinType>> skinTypes = new HashMap<>();
		jdbc.query("SELECT product_id, skin_type FROM product_skin_types WHERE product_id IN (:ids)", params,
				rs -> {
					skinTypes.computeIfAbsent(rs.getLong("product_id"), k -> new HashSet<>())
						.add(SkinType.valueOf(rs.getString("skin_type")));
				});

		Map<Long, Set<String>> concerns = new HashMap<>();
		jdbc.query("""
				SELECT t.product_id, c.code FROM product_concern_tags t JOIN skin_concerns c ON c.id = t.concern_id
				WHERE t.product_id IN (:ids)
				""", params, rs -> {
			concerns.computeIfAbsent(rs.getLong("product_id"), k -> new HashSet<>()).add(rs.getString("code"));
		});

		Map<Long, List<ProductFacts.Line>> lines = new HashMap<>();
		jdbc.query("""
				SELECT product_id, raw_name, ingredient_id FROM product_ingredients
				WHERE product_id IN (:ids) ORDER BY product_id, display_order
				""", params, rs -> {
			lines.computeIfAbsent(rs.getLong("product_id"), k -> new ArrayList<>())
				.add(new ProductFacts.Line(rs.getString("raw_name"), (Long) rs.getObject("ingredient_id", Long.class)));
		});

		Map<Long, ProductFacts> result = new LinkedHashMap<>();
		for (Long id : productIds) {
			if (!prices.containsKey(id)) {
				continue;
			}
			List<ProductFacts.Line> productLines = lines.getOrDefault(id, List.of());
			// 상품 상세의 데이터 부족(ProductService.dataIssues)과 같은 기준
			boolean sufficient = complete.get(id) && !productLines.isEmpty()
					&& productLines.stream().allMatch(line -> line.ingredientId() != null);
			result.put(id, new ProductFacts(id, skinTypes.getOrDefault(id, Set.of()), concerns.getOrDefault(id, Set.of()),
					productLines, prices.get(id), sufficient, null));
		}
		return result;
	}
}
