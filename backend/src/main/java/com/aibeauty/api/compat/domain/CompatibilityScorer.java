package com.aibeauty.api.compat.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.aibeauty.api.product.domain.SkinType;

/**
 * 궁합 점수 계산기 (기획서 5.2·5.3, FR-REC-01·02·08, docs/scoring.md).
 * 스프링·DB에 기대지 않는 순수 계산이라, 같은 규칙·프로필·상품 정보면 늘 같은 결과가 나온다 (FR-REC-07).
 *
 * <p>판정 순서
 * <ol>
 *   <li>기피 성분이 하나라도 있으면 점수와 관계없이 AVOID</li>
 *   <li>전성분이 부족하거나 확인 안 된 성분이 있으면 NO_DATA (확인 안 된 성분에 기피 성분이 있을 수 있다)</li>
 *   <li>항목별 점수를 가중 평균. 정보가 없는 항목은 0점으로 추정하지 않고 빼서 남은 가중치로 다시 나눈다.
 *       남은 가중치가 기준보다 적으면 CHECK, 아니면 기준 점수 이상 GOOD, 미만 CHECK</li>
 * </ol>
 * 문구는 효능을 약속하지 않고 "정보가 맞는지"만 말한다.
 */
public final class CompatibilityScorer {

	private CompatibilityScorer() {
	}

	public static CompatResult score(ScoringRule rule, ScoringProfile profile, ProductFacts product) {
		List<String> notices = new ArrayList<>();
		if (profile.sensitive() && profile.avoided().isEmpty()) {
			notices.add("민감한 편이라면 피하고 싶은 성분을 등록해 보세요. 그 성분이 든 제품을 알려드려요.");
		}

		List<CompatResult.FactorScore> factors = List.of(concern(rule, profile, product), skinType(rule, profile, product),
				preferred(rule, profile, product), price(rule, profile, product), review(rule, product));

		List<CompatResult.AvoidedHit> avoided = avoidedHits(profile, product);
		if (!avoided.isEmpty()) {
			CompatResult.AvoidedHit first = avoided.getFirst();
			String name = first.rawName().equals(first.standardName()) ? first.standardName()
					: first.standardName() + "(" + first.rawName() + ")";
			String reason = avoided.size() == 1 ? "기피 성분 " + name + "이(가) 들어 있어요"
					: "기피 성분 " + name + " 외 " + (avoided.size() - 1) + "개가 들어 있어요";
			return new CompatResult(product.productId(), Badge.AVOID, null, reason, factors, avoided, notices);
		}
		if (!product.dataSufficient()) {
			return new CompatResult(product.productId(), Badge.NO_DATA, null, "성분 정보가 부족해 궁합을 판단하지 않았어요",
					factors, List.of(), notices);
		}

		double weightSum = factors.stream().filter(CompatResult.FactorScore::available)
			.mapToDouble(CompatResult.FactorScore::weight).sum();
		if (weightSum < rule.thresholds().minAvailableWeight()) {
			Double total = weightSum == 0 ? null : round(weighted(factors) / weightSum);
			return new CompatResult(product.productId(), Badge.CHECK, total, "판단할 정보가 적어 확인이 필요해요", factors,
					List.of(), notices);
		}
		double total = round(weighted(factors) / weightSum);
		Badge badge = total >= rule.thresholds().good() ? Badge.GOOD : Badge.CHECK;
		return new CompatResult(product.productId(), badge, total, reason(badge, factors), factors, List.of(), notices);
	}

	// --- 항목 ---------------------------------------------------------------

	private static CompatResult.FactorScore concern(ScoringRule rule, ScoringProfile profile, ProductFacts product) {
		if (profile.concerns().isEmpty()) {
			return skipped(Factor.CONCERN, "선택한 피부 고민이 없어 반영하지 않았어요");
		}
		if (product.concernCodes().isEmpty()) {
			return skipped(Factor.CONCERN, "상품의 피부 고민 정보가 없어 반영하지 않았어요");
		}
		List<String> matched = profile.concerns().entrySet().stream()
			.filter(e -> product.concernCodes().contains(e.getKey()))
			.map(Map.Entry::getValue)
			.toList();
		double score = 100.0 * matched.size() / profile.concerns().size();
		String message;
		if (matched.size() == profile.concerns().size()) {
			message = "선택하신 고민(" + String.join(", ", matched) + ")과 관련된 특징을 내세운 제품이에요";
		}
		else if (!matched.isEmpty()) {
			message = "선택하신 고민 중 " + String.join(", ", matched) + "과(와) 관련된 특징을 내세운 제품이에요";
		}
		else {
			message = "선택하신 고민(" + String.join(", ", profile.concerns().values()) + ")과 관련된 특징은 없어요";
		}
		return new CompatResult.FactorScore(Factor.CONCERN, true, score, rule.weights().concern(), message);
	}

	private static CompatResult.FactorScore skinType(ScoringRule rule, ScoringProfile profile, ProductFacts product) {
		if (product.skinTypes().isEmpty()) {
			return skipped(Factor.SKIN_TYPE, "상품의 피부 타입 정보가 없어 반영하지 않았어요");
		}
		String mine = profile.skinType().label();
		if (product.skinTypes().contains(profile.skinType())) {
			return new CompatResult.FactorScore(Factor.SKIN_TYPE, true, 100, rule.weights().skinType(),
					mine + " 피부용으로 분류된 제품이에요");
		}
		String suitable = product.skinTypes().stream().sorted().map(SkinType::label).collect(Collectors.joining("·"));
		return new CompatResult.FactorScore(Factor.SKIN_TYPE, true, 0, rule.weights().skinType(),
				mine + " 피부용으로 분류되지 않았어요 (적합: " + suitable + ")");
	}

	private static CompatResult.FactorScore preferred(ScoringRule rule, ScoringProfile profile, ProductFacts product) {
		if (profile.preferred().isEmpty()) {
			return skipped(Factor.PREFERRED, "등록한 선호 성분이 없어 반영하지 않았어요");
		}
		Set<Long> ids = ingredientIds(product);
		List<String> found = profile.preferred().entrySet().stream()
			.filter(e -> ids.contains(e.getKey()))
			.map(Map.Entry::getValue)
			.toList();
		if (found.isEmpty()) {
			return new CompatResult.FactorScore(Factor.PREFERRED, true, 0, rule.weights().preferred(),
					"선호 성분이 들어 있지 않아요");
		}
		double score = found.size() >= 2 ? 100 : rule.thresholds().preferredOne();
		return new CompatResult.FactorScore(Factor.PREFERRED, true, score, rule.weights().preferred(),
				"선호 성분 " + found.size() + "개가 들어 있어요 (" + String.join(", ", found) + ")");
	}

	private static CompatResult.FactorScore price(ScoringRule rule, ScoringProfile profile, ProductFacts product) {
		if (!profile.hasBudget()) {
			return skipped(Factor.PRICE, "예산을 정하지 않아 반영하지 않았어요");
		}
		if (product.price() == null) {
			return skipped(Factor.PRICE, "가격 정보가 없어 반영하지 않았어요");
		}
		int price = product.price();
		Integer min = profile.budgetMin();
		Integer max = profile.budgetMax();
		double weight = rule.weights().price();
		if ((min == null || price >= min) && (max == null || price <= max)) {
			return new CompatResult.FactorScore(Factor.PRICE, true, 100, weight, "설정하신 예산 안이에요");
		}
		double tolerance = rule.thresholds().priceTolerance();
		boolean near = (min != null && price < min && price >= min * (1 - tolerance))
				|| (max != null && price > max && price <= max * (1 + tolerance));
		if (near) {
			return new CompatResult.FactorScore(Factor.PRICE, true, rule.thresholds().priceNear(), weight,
					"설정하신 예산을 조금 벗어나요");
		}
		return new CompatResult.FactorScore(Factor.PRICE, true, 0, weight, "설정하신 예산을 벗어나요");
	}

	private static CompatResult.FactorScore review(ScoringRule rule, ProductFacts product) {
		ProductFacts.ReviewTrend trend = product.review();
		if (trend == null || trend.samples() == 0) {
			return skipped(Factor.REVIEW, "아직 분석된 리뷰가 없어 반영하지 않았어요");
		}
		boolean small = trend.samples() < rule.thresholds().reviewMinSamples();
		double weight = rule.weights().review() * (small ? rule.thresholds().reviewSmallSampleFactor() : 1);
		long percent = Math.round(trend.positiveRatio() * 100);
		String message = "내 고민을 언급한 리뷰 " + trend.samples() + "건 중 긍정이 " + percent + "%예요"
				+ (small ? " (표본이 적어 참고용이에요)" : "");
		return new CompatResult.FactorScore(Factor.REVIEW, true, trend.positiveRatio() * 100, weight, message);
	}

	// --- 도움 함수 -------------------------------------------------------------

	private static List<CompatResult.AvoidedHit> avoidedHits(ScoringProfile profile, ProductFacts product) {
		List<CompatResult.AvoidedHit> hits = new ArrayList<>();
		Set<Long> seen = new LinkedHashSet<>();
		for (ProductFacts.Line line : product.ingredients()) {
			Long id = line.ingredientId();
			if (id != null && profile.avoided().containsKey(id) && seen.add(id)) {
				hits.add(new CompatResult.AvoidedHit(id, profile.avoided().get(id), line.rawName()));
			}
		}
		return hits;
	}

	private static Set<Long> ingredientIds(ProductFacts product) {
		Set<Long> ids = new LinkedHashSet<>();
		for (ProductFacts.Line line : product.ingredients()) {
			if (line.ingredientId() != null) ids.add(line.ingredientId());
		}
		return ids;
	}

	private static CompatResult.FactorScore skipped(Factor factor, String message) {
		return new CompatResult.FactorScore(factor, false, 0, 0, message);
	}

	private static double weighted(List<CompatResult.FactorScore> factors) {
		return factors.stream().filter(CompatResult.FactorScore::available).mapToDouble(f -> f.weight() * f.score()).sum();
	}

	/**
	 * 카드의 핵심 이유 한 줄. GOOD은 점수에 가장 크게 기여한 항목, CHECK는 점수를 가장 많이 깎은 항목의 문구.
	 * 같으면 Factor 순서가 앞선 항목 (결과가 늘 같도록).
	 */
	private static String reason(Badge badge, List<CompatResult.FactorScore> factors) {
		Comparator<CompatResult.FactorScore> order = badge == Badge.GOOD
				? Comparator.comparingDouble((CompatResult.FactorScore f) -> f.weight() * f.score()).reversed()
				: Comparator.comparingDouble((CompatResult.FactorScore f) -> f.weight() * (100 - f.score())).reversed();
		return factors.stream()
			.filter(CompatResult.FactorScore::available)
			.sorted(order.thenComparing(f -> f.factor().ordinal()))
			.findFirst()
			.map(CompatResult.FactorScore::message)
			.orElse("판단할 정보가 적어 확인이 필요해요");
	}

	/** 소수 둘째 자리 (추천 결과 total_score numeric(5,2)와 같게) */
	private static double round(double value) {
		return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
	}
}
