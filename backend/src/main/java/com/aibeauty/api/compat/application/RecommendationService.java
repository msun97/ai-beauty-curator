package com.aibeauty.api.compat.application;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.auth.application.SkinDataConsentService;
import com.aibeauty.api.compat.domain.CompatResult;
import com.aibeauty.api.compat.domain.CompatibilityScorer;
import com.aibeauty.api.compat.domain.ExclusionPolicy;
import com.aibeauty.api.compat.domain.ExclusionResult;
import com.aibeauty.api.compat.domain.ProductFacts;
import com.aibeauty.api.compat.domain.ScoringProfile;
import com.aibeauty.api.compat.domain.ScoringRule;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.product.domain.CategoryRepository;
import com.aibeauty.api.profile.domain.ProfileErrorCode;
import com.aibeauty.api.user.domain.UserRepository;

/**
 * 개인화 추천 계산 (FR-REC-03·04·07, docs/scoring.md).
 * 동의 확인 → 프로필 → 활성 규칙 → 후보 → 제외 → 점수 → 정렬 → 상위 20개 → 저장.
 *
 * <p>회원 행을 잠근 뒤 피부 정보 동의를 확인한다 (FIX-013). 동의 철회(같은 행을 잠금)와 동시에 와도
 * 철회 뒤에 피부 정보 사본이 담긴 추천이 남지 않는다.
 */
@Service
public class RecommendationService {

	/** 추천 개수 (FR-REC-03) */
	public static final int LIMIT = 20;

	private final UserRepository userRepository;
	private final SkinDataConsentService skinDataConsentService;
	private final CategoryRepository categoryRepository;
	private final ScoringRuleReader ruleReader;
	private final ScoringInputLoader inputLoader;
	private final RecommendationStore store;

	public RecommendationService(UserRepository userRepository, SkinDataConsentService skinDataConsentService,
			CategoryRepository categoryRepository, ScoringRuleReader ruleReader, ScoringInputLoader inputLoader,
			RecommendationStore store) {
		this.userRepository = userRepository;
		this.skinDataConsentService = skinDataConsentService;
		this.categoryRepository = categoryRepository;
		this.ruleReader = ruleReader;
		this.inputLoader = inputLoader;
		this.store = store;
	}

	/**
	 * 지금 프로필로 새로 추천하고 저장한다.
	 *
	 * @param categoryCode 카테고리별 추천이면 카테고리 코드(예: SERUM), 전체면 null
	 */
	@Transactional
	public SavedRecommendation recommend(long userId, String categoryCode) {
		userRepository.findByIdForUpdate(userId)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
		skinDataConsentService.requireConsent(userId);
		ScoringProfile profile = inputLoader.profile(userId)
			.orElseThrow(() -> new BusinessException(ProfileErrorCode.SKIN_PROFILE_NOT_FOUND));
		Long categoryId = categoryId(categoryCode);

		ScoringRule rule = ruleReader.active();
		Map<Long, ProductFacts> products = inputLoader.products(inputLoader.candidateIds(categoryId));
		ExclusionResult exclusion = ExclusionPolicy.apply(profile, products.values(), inputLoader.notInterested(userId));
		List<CompatResult> ranked = rank(exclusion.candidates().stream()
			.map(product -> CompatibilityScorer.score(rule, profile, product))
			.toList(), LIMIT);

		long id = store.save(userId, categoryId, rule, profile, exclusion, ranked);
		return store.find(userId, id).orElseThrow();
	}

	/**
	 * 점수 높은 순, 같으면 상품 ID 순으로 상위 limit개 (늘 같은 순서 - FR-REC-07).
	 * 점수를 못 낸 결과는 0점으로 본다.
	 */
	static List<CompatResult> rank(List<CompatResult> results, int limit) {
		return results.stream()
			.sorted(Comparator.comparingDouble((CompatResult r) -> r.totalScore() == null ? 0 : r.totalScore())
				.reversed()
				.thenComparingLong(CompatResult::productId))
			.limit(limit)
			.toList();
	}

	private Long categoryId(String categoryCode) {
		if (categoryCode == null || categoryCode.isBlank()) {
			return null;
		}
		return categoryRepository.findByCode(categoryCode)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.INVALID_INPUT, "category=" + categoryCode))
			.getId();
	}
}
