package com.aibeauty.api.compare.application;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import com.aibeauty.api.auth.domain.AuthErrorCode;
import com.aibeauty.api.compat.application.CompatService;
import com.aibeauty.api.compat.domain.CompatResult;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.product.application.ProductCard;
import com.aibeauty.api.product.application.ProductCardQuery;
import com.aibeauty.api.profile.domain.ProfileErrorCode;
import com.aibeauty.api.review.analysis.ReviewTopic;

/**
 * 비교 화면 (FR-CMP-02). 비회원도 볼 수 있다.
 *
 * - 상품은 1~3개, 보낸 순서대로 열을 만든다. 없거나 숨긴 상품은 빼고 unavailableProductIds로 알린다 (브라우저 목록에서 지우게).
 * - 전성분은 표시 순서대로, 비교하는 모든 상품에 든 표준 성분이면 common. 매칭되지 않은 성분은 같은지 알 수 없어 common이 아니다.
 * - 리뷰 경향은 분석 실행마다 갱신되는 집계(product_review_stats)를 읽는다. 아직 집계 전이면 빈 목록.
 * - 로그인했고 피부 정보 동의·프로필이 있으면 상품마다 궁합 결과를 붙이고, 든 기피 성분을 avoided로 표시한다.
 *   볼 수 없으면 궁합 없이 나머지를 주고 compatStatus로 이유를 알린다 (화면이 로그인·동의·프로필 입력을 안내).
 */
@Service
public class CompareViewService {

	private final NamedParameterJdbcTemplate jdbc;
	private final ProductCardQuery productCardQuery;
	private final CompatService compatService;

	public CompareViewService(NamedParameterJdbcTemplate jdbc, ProductCardQuery productCardQuery,
			CompatService compatService) {
		this.jdbc = jdbc;
		this.productCardQuery = productCardQuery;
		this.compatService = compatService;
	}

	/**
	 * @param productIds 1~3개, 중복 없이. 아니면 INVALID_INPUT
	 * @param userId 로그인 사용자. 비회원이면 null
	 */
	public Comparison compare(List<Long> productIds, Long userId) {
		if (productIds.isEmpty() || productIds.size() > CompareListService.MAX_ITEMS
				|| new HashSet<>(productIds).size() != productIds.size()) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "productIds=" + productIds);
		}
		Map<Long, ProductCard> cards = productCardQuery.findByIds(productIds);
		List<Long> found = productIds.stream().filter(cards::containsKey).toList();
		List<Long> unavailable = productIds.stream().filter(id -> !cards.containsKey(id)).toList();

		Map<Long, List<IngredientLine>> ingredients = ingredients(found);
		Set<Long> common = commonIngredientIds(found, ingredients);
		Map<Long, List<TopicStat>> topics = reviewTopics(found);
		CompatStatus compatStatus = CompatStatus.AVAILABLE;
		Map<Long, CompatResult> compat = Map.of();
		if (userId == null) {
			compatStatus = CompatStatus.LOGIN_REQUIRED;
		}
		else if (!found.isEmpty()) {
			try {
				compat = compatService.badges(userId, found);
			}
			catch (BusinessException e) {
				if (e.errorCode() == AuthErrorCode.SKIN_DATA_CONSENT_REQUIRED) {
					compatStatus = CompatStatus.CONSENT_REQUIRED;
				}
				else if (e.errorCode() == ProfileErrorCode.SKIN_PROFILE_NOT_FOUND) {
					compatStatus = CompatStatus.PROFILE_REQUIRED;
				}
				else {
					throw e;
				}
			}
		}

		List<Column> columns = new ArrayList<>();
		for (long id : found) {
			CompatResult result = compat.get(id);
			Set<Long> avoided = new HashSet<>();
			if (result != null) {
				result.avoided().forEach(hit -> avoided.add(hit.ingredientId()));
			}
			List<Ingredient> lines = ingredients.getOrDefault(id, List.of())
				.stream()
				.map(line -> new Ingredient(line.order(), line.rawName(), line.ingredientId(), line.standardName(),
						line.ingredientId() != null && common.contains(line.ingredientId()),
						line.ingredientId() != null && avoided.contains(line.ingredientId())))
				.toList();
			columns.add(new Column(cards.get(id), lines, topics.getOrDefault(id, List.of()), result));
		}
		return new Comparison(columns, unavailable, compatStatus);
	}

	private Map<Long, List<IngredientLine>> ingredients(List<Long> productIds) {
		Map<Long, List<IngredientLine>> result = new HashMap<>();
		if (productIds.isEmpty()) {
			return result;
		}
		jdbc.query("""
				SELECT pi.product_id, pi.display_order, pi.raw_name, pi.ingredient_id, i.standard_name
				FROM product_ingredients pi LEFT JOIN ingredients i ON i.id = pi.ingredient_id
				WHERE pi.product_id IN (:ids)
				ORDER BY pi.product_id, pi.display_order
				""", new MapSqlParameterSource("ids", productIds), rs -> {
			result.computeIfAbsent(rs.getLong("product_id"), k -> new ArrayList<>())
				.add(new IngredientLine(rs.getInt("display_order"), rs.getString("raw_name"),
						(Long) rs.getObject("ingredient_id", Long.class), rs.getString("standard_name")));
		});
		return result;
	}

	/** 비교하는 모든 상품에 든 표준 성분. 상품이 하나면 비교할 대상이 없어 비어 있다 */
	private static Set<Long> commonIngredientIds(List<Long> productIds, Map<Long, List<IngredientLine>> ingredients) {
		if (productIds.size() < 2) {
			return Set.of();
		}
		Set<Long> common = null;
		for (long id : productIds) {
			Set<Long> ids = new LinkedHashSet<>();
			ingredients.getOrDefault(id, List.of()).forEach(line -> {
				if (line.ingredientId() != null) {
					ids.add(line.ingredientId());
				}
			});
			if (common == null) {
				common = ids;
			}
			else {
				common.retainAll(ids);
			}
		}
		return common;
	}

	/** 주제 순서는 ReviewTopic 순서 */
	private Map<Long, List<TopicStat>> reviewTopics(List<Long> productIds) {
		Map<Long, Map<ReviewTopic, TopicStat>> byProduct = new HashMap<>();
		if (productIds.isEmpty()) {
			return Map.of();
		}
		jdbc.query("""
				SELECT product_id, topic, positive_count, neutral_count, negative_count
				FROM product_review_stats WHERE product_id IN (:ids)
				""", new MapSqlParameterSource("ids", productIds), rs -> {
			ReviewTopic topic = ReviewTopic.valueOf(rs.getString("topic"));
			byProduct.computeIfAbsent(rs.getLong("product_id"), k -> new HashMap<>())
				.put(topic, new TopicStat(topic, rs.getInt("positive_count"), rs.getInt("neutral_count"),
						rs.getInt("negative_count")));
		});
		Map<Long, List<TopicStat>> result = new HashMap<>();
		byProduct.forEach((id, stats) -> {
			List<TopicStat> ordered = new ArrayList<>();
			for (ReviewTopic topic : ReviewTopic.values()) {
				if (stats.containsKey(topic)) {
					ordered.add(stats.get(topic));
				}
			}
			result.put(id, ordered);
		});
		return result;
	}

	private record IngredientLine(int order, String rawName, Long ingredientId, String standardName) {
	}

	/**
	 * @param ingredientId 매칭된 표준 성분. 매칭 전이면 null
	 * @param common 비교하는 모든 상품에 든 성분인지 (아니면 차이 성분)
	 * @param avoided 내 기피 성분인지 (궁합을 볼 수 없으면 늘 false)
	 */
	public record Ingredient(int order, String rawName, Long ingredientId, String standardName, boolean common,
			boolean avoided) {
	}

	public record TopicStat(ReviewTopic topic, int positive, int neutral, int negative) {
	}

	/**
	 * @param reviewTopics 주제별 리뷰 수. 아직 집계 전이면 빈 목록
	 * @param compat 궁합 결과. 볼 수 없으면 null
	 */
	public record Column(ProductCard product, List<Ingredient> ingredients, List<TopicStat> reviewTopics,
			CompatResult compat) {
	}

	/** 궁합을 붙였는지, 못 붙였다면 왜인지 */
	public enum CompatStatus {
		AVAILABLE, LOGIN_REQUIRED, CONSENT_REQUIRED, PROFILE_REQUIRED
	}

	/**
	 * @param columns 보낸 순서대로
	 * @param unavailableProductIds 없거나 숨긴 상품
	 */
	public record Comparison(List<Column> columns, List<Long> unavailableProductIds, CompatStatus compatStatus) {

		public boolean mixedCategory() {
			return columns.stream().map(column -> column.product().categoryCode()).distinct().count() > 1;
		}
	}
}
