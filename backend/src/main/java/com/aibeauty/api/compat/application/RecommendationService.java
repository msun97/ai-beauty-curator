package com.aibeauty.api.compat.application;

import java.time.Instant;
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
	 * 가장 최근 추천 (다시 계산하지 않음). 없으면 NOT_FOUND (화면은 새로 추천받기를 보여준다).
	 * 동의 철회 상태면 저장된 결과도 지워졌으므로 "없음" 대신 동의가 필요하다고 알린다 (FIX-013).
	 */
	@Transactional(readOnly = true)
	public View latest(long userId, String categoryCode) {
		skinDataConsentService.requireConsent(userId);
		SavedRecommendation saved = store.findLatest(userId, categoryId(categoryCode))
			.orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "recommendation latest"));
		return view(userId, saved);
	}

	/** 저장된 특정 추천 (본인 것만). 남의 것이거나 없으면 NOT_FOUND */
	@Transactional(readOnly = true)
	public View find(long userId, long recommendationId) {
		skinDataConsentService.requireConsent(userId);
		SavedRecommendation saved = store.find(userId, recommendationId)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "recommendationId=" + recommendationId));
		return view(userId, saved);
	}

	/** 방금 계산한 추천을 화면용으로 (계산 직후라 프로필도 규칙도 바뀌지 않았다) */
	public static View fresh(SavedRecommendation saved) {
		return new View(saved, false, false);
	}

	/**
	 * 저장 뒤 피부 프로필이 바뀌었으면 profileChanged (화면: "프로필이 바뀌었어요. 다시 추천받기" - FR-PRF-04).
	 * 선호·기피 성분이 바뀐 경우도 포함한다. 저장 뒤 활성 규칙 버전이 바뀌었으면 ruleChanged (FR-ADM-08).
	 */
	private View view(long userId, SavedRecommendation saved) {
		Instant changedAt = inputLoader.profileChangedAt(userId).orElse(null);
		return new View(saved, changedAt == null || changedAt.isAfter(saved.createdAt()),
				saved.ruleVersionId() != ruleReader.active().id());
	}

	/**
	 * @param profileChanged 저장 뒤 프로필(선호·기피 성분 포함)이 바뀌었거나 프로필이 없어졌는지
	 * @param ruleChanged 저장 뒤 추천 기준(활성 규칙 버전)이 바뀌었는지
	 */
	public record View(SavedRecommendation recommendation, boolean profileChanged, boolean ruleChanged) {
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
