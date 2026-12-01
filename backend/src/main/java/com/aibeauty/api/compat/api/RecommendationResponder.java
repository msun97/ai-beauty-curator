package com.aibeauty.api.compat.api;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.compat.api.dto.ResRecommendationDTO;
import com.aibeauty.api.compat.application.RecommendationService;
import com.aibeauty.api.compat.application.SavedRecommendation;
import com.aibeauty.api.product.api.dto.ResProductCardDTO;
import com.aibeauty.api.product.application.ProductCard;
import com.aibeauty.api.product.application.ProductCardQuery;
import com.aibeauty.api.product.domain.CategoryRepository;

/**
 * 저장된 추천을 화면 응답으로 바꾼다. 상품 카드는 한 번에 불러오고, 그 뒤 숨겨진 상품은 뺀다.
 */
@Component
public class RecommendationResponder {

	private final ProductCardQuery productCardQuery;
	private final CategoryRepository categoryRepository;

	public RecommendationResponder(ProductCardQuery productCardQuery, CategoryRepository categoryRepository) {
		this.productCardQuery = productCardQuery;
		this.categoryRepository = categoryRepository;
	}

	@Transactional(readOnly = true)
	public ResRecommendationDTO toResponse(RecommendationService.View view) {
		SavedRecommendation saved = view.recommendation();
		Map<Long, ProductCard> cards = productCardQuery
			.findByIds(saved.items().stream().map(SavedRecommendation.Item::productId).toList());

		List<ResRecommendationDTO.Item> items = saved.items().stream()
			.map(item -> {
				ProductCard card = cards.get(item.productId());
				if (card == null) {
					return null;
				}
				return new ResRecommendationDTO.Item(item.rank(), ResProductCardDTO.from(card),
						new ResRecommendationDTO.Badge(item.badge().name(), item.badge().label()), item.totalScore(),
						item.breakdown().reason(),
						item.breakdown().factors().stream()
							.map(f -> new ResRecommendationDTO.Factor(f.factor().name(), f.available(), f.score(), f.weight(),
									f.message()))
							.toList(),
						item.breakdown().notices());
			})
			.filter(Objects::nonNull)
			.toList();

		Map<String, Integer> counts = new LinkedHashMap<>();
		saved.exclusion().forEach((reason, count) -> counts.put(reason.name(), count));
		int total = counts.values().stream().mapToInt(Integer::intValue).sum();

		ResRecommendationDTO.Category category = saved.categoryId() == null ? null
				: categoryRepository.findById(saved.categoryId())
					.map(c -> new ResRecommendationDTO.Category(c.getCode(), c.getName()))
					.orElse(null);

		return new ResRecommendationDTO(saved.id(), saved.ruleVersion(), saved.createdAt(), category, view.profileChanged(), view.ruleChanged(),
				new ResRecommendationDTO.Exclusion(total, counts, saved.exclusionMessages()), ResRecommendationDTO.DISCLAIMER,
				items);
	}
}
