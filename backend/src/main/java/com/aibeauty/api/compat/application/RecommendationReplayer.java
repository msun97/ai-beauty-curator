package com.aibeauty.api.compat.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.compat.domain.CompatResult;
import com.aibeauty.api.compat.domain.CompatibilityScorer;
import com.aibeauty.api.compat.domain.ProductFacts;
import com.aibeauty.api.compat.domain.ScoringProfile;
import com.aibeauty.api.compat.domain.ScoringRule;

/**
 * 저장된 추천을 같은 규칙 버전과 프로필 사본으로 다시 계산해, 저장된 근거와 같은지 확인한다 (FR-REC-07 검증).
 * 상품 정보(태그·전성분·가격)가 그 뒤에 바뀌었다면 달라질 수 있고, 무엇이 달라졌는지 알려준다.
 */
@Component
public class RecommendationReplayer {

	private final ScoringRuleReader ruleReader;
	private final ScoringInputLoader inputLoader;

	public RecommendationReplayer(ScoringRuleReader ruleReader, ScoringInputLoader inputLoader) {
		this.ruleReader = ruleReader;
		this.inputLoader = inputLoader;
	}

	/** 지금 상품 정보로 다시 계산 */
	@Transactional(readOnly = true)
	public Report replay(SavedRecommendation saved) {
		List<Long> productIds = saved.items().stream().map(SavedRecommendation.Item::productId).toList();
		return replay(saved, inputLoader.products(productIds));
	}

	/** 주어진 상품 정보로 다시 계산 (테스트·점검용) */
	public Report replay(SavedRecommendation saved, Map<Long, ProductFacts> products) {
		ScoringRule rule = ruleReader.byId(saved.ruleVersionId())
			.orElseThrow(() -> new IllegalStateException("규칙 버전이 없습니다: " + saved.ruleVersionId()));
		ScoringProfile profile = saved.profile().toProfile();
		List<String> differences = new ArrayList<>();
		for (SavedRecommendation.Item item : saved.items()) {
			ProductFacts facts = products.get(item.productId());
			if (facts == null) {
				differences.add(item.rank() + "위 상품 " + item.productId() + ": 지금은 노출되지 않음");
				continue;
			}
			CompatResult result = CompatibilityScorer.score(rule, profile, facts);
			double score = result.totalScore() == null ? 0 : result.totalScore();
			if (score != item.totalScore() || !Objects.equals(BreakdownSnapshot.from(result), item.breakdown())) {
				differences.add(item.rank() + "위 상품 " + item.productId() + ": 저장 " + item.totalScore() + "점 → 다시 계산 "
						+ score + "점 (" + result.badge().label() + ")");
			}
		}
		return new Report(differences.isEmpty(), differences);
	}

	/** @param differences 달라진 상품과 내용 (같으면 빈 목록) */
	public record Report(boolean reproducible, List<String> differences) {
	}
}
