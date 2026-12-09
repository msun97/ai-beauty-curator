package com.aibeauty.api.compat.api;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.compat.api.dto.ResRecommendationDTO;
import com.aibeauty.api.compat.application.RecommendationFeedbackService;
import com.aibeauty.api.compat.application.RecommendationService;
import com.aibeauty.api.compat.application.SavedRecommendation;
import com.aibeauty.api.compat.domain.FeedbackType;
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
	private final RecommendationFeedbackService feedbackService;

	public RecommendationResponder(ProductCardQuery productCardQuery, CategoryRepository categoryRepository,
			RecommendationFeedbackService feedbackService) {
		this.productCardQuery = productCardQuery;
		this.categoryRepository = categoryRepository;
		this.feedbackService = feedbackService;
	}

	/** 항목마다 지금 남아 있는 피드백을 붙인다 (저장된 추천은 고치지 않는다) */
	@Transactional(readOnly = true)
	public ResRecommendationDTO toResponse(long userId, RecommendationService.View view) {
		SavedRecommendation saved = view.recommendation();
		List<Long> productIds = saved.items().stream().map(SavedRecommendation.Item::productId).toList();
		Map<Long, ProductCard> cards = productCardQuery.findByIds(productIds);
		Map<Long, FeedbackType> feedbacks = feedbackService.current(userId, productIds);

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
						item.breakdown().notices(),
						feedbacks.containsKey(item.productId()) ? feedbacks.get(item.productId()).name() : null);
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
