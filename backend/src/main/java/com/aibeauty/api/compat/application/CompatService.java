package com.aibeauty.api.compat.application;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.auth.application.SkinDataConsentService;
import com.aibeauty.api.compat.domain.Badge;
import com.aibeauty.api.compat.domain.CompatResult;
import com.aibeauty.api.compat.domain.CompatibilityScorer;
import com.aibeauty.api.compat.domain.ExclusionPolicy;
import com.aibeauty.api.compat.domain.ProductFacts;
import com.aibeauty.api.compat.domain.ScoringProfile;
import com.aibeauty.api.compat.domain.ScoringRule;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.profile.domain.ProfileErrorCode;

/**
 * 궁합 판정 (FR-REC-01·02·05). 추천과 달리 저장하지 않고 요청마다 계산한다 (프로필이 바뀌면 바로 반영 - FR-PRF-04).
 * 피부 정보 동의를 철회했으면 SKIN_DATA_CONSENT_REQUIRED, 프로필이 없으면 SKIN_PROFILE_NOT_FOUND (FIX-013).
 *
 * <p>상품 상세·배지는 기피 성분이 있어도 빼지 않고 "기피 성분 포함"으로 알린다 (기획서 5.3). 대안 추천만 제외 정책을 쓴다.
 */
@Service
public class CompatService {

	/** 배지를 한 번에 계산하는 최대 상품 수 */
	public static final int MAX_BADGES = 50;
	/** 대안 추천 수 (FR-REC-05) */
	public static final int ALTERNATIVES = 3;

	private final SkinDataConsentService skinDataConsentService;
	private final ScoringRuleReader ruleReader;
	private final ScoringInputLoader inputLoader;

	public CompatService(SkinDataConsentService skinDataConsentService, ScoringRuleReader ruleReader,
			ScoringInputLoader inputLoader) {
		this.skinDataConsentService = skinDataConsentService;
		this.ruleReader = ruleReader;
		this.inputLoader = inputLoader;
	}

	/** 상품 하나의 궁합 (상품 상세). 없거나 숨긴 상품이면 NOT_FOUND */
	@Transactional(readOnly = true)
	public CompatResult forProduct(long userId, long productId) {
		ScoringProfile profile = profileWithConsent(userId);
		ProductFacts product = inputLoader.products(List.of(productId)).get(productId);
		if (product == null) {
			throw new BusinessException(CommonErrorCode.NOT_FOUND, "productId=" + productId);
		}
		return CompatibilityScorer.score(ruleReader.active(), profile, product);
	}

	/** 여러 상품의 궁합 (목록 카드 배지). 없거나 숨긴 상품은 결과에서 빠진다. 요청 순서를 지킨다 */
	@Transactional(readOnly = true)
	public Map<Long, CompatResult> badges(long userId, Collection<Long> productIds) {
		if (productIds.isEmpty() || productIds.size() > MAX_BADGES) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "productIds size=" + productIds.size());
		}
		ScoringProfile profile = profileWithConsent(userId);
		ScoringRule rule = ruleReader.active();
		Map<Long, CompatResult> results = new LinkedHashMap<>();
		inputLoader.products(productIds).forEach((id, product) -> results.put(id, CompatibilityScorer.score(rule, profile, product)));
		return results;
	}

	/**
	 * "비슷한 제품 중 잘 맞는 제품" (FR-REC-05): 같은 카테고리에서 기준 상품을 빼고 제외 정책을 적용한 뒤,
	 * "잘 맞아요"인 상품만 점수순(같으면 상품 ID 순)으로 최대 3개. 없으면 빈 목록 (화면은 영역을 숨긴다).
	 */
	@Transactional(readOnly = true)
	public List<CompatResult> alternatives(long userId, long productId) {
		ScoringProfile profile = profileWithConsent(userId);
		Long categoryId = inputLoader.categoryOf(productId)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "productId=" + productId));
		ScoringRule rule = ruleReader.active();
		List<Long> candidateIds = inputLoader.candidateIds(categoryId).stream().filter(id -> id != productId).toList();
		Map<Long, ProductFacts> products = inputLoader.products(candidateIds);
		List<CompatResult> good = ExclusionPolicy.apply(profile, products.values(), inputLoader.notInterested(userId))
			.candidates()
			.stream()
			.map(product -> CompatibilityScorer.score(rule, profile, product))
			.filter(result -> result.badge() == Badge.GOOD)
			.toList();
		return RecommendationService.rank(good, ALTERNATIVES);
	}

	private ScoringProfile profileWithConsent(long userId) {
		skinDataConsentService.requireConsent(userId);
		return inputLoader.profile(userId).orElseThrow(() -> new BusinessException(ProfileErrorCode.SKIN_PROFILE_NOT_FOUND));
	}
}
