package com.aibeauty.api.compat;

import static com.aibeauty.api.compat.CompatibilityScorerTest.ALCOHOL;
import static com.aibeauty.api.compat.CompatibilityScorerTest.CALMING_SERUM;
import static com.aibeauty.api.compat.CompatibilityScorerTest.FRAGRANCE;
import static com.aibeauty.api.compat.CompatibilityScorerTest.HARIN;
import static com.aibeauty.api.compat.CompatibilityScorerTest.JISU;
import static com.aibeauty.api.compat.CompatibilityScorerTest.MOISTURE_CREAM;
import static com.aibeauty.api.compat.CompatibilityScorerTest.SEOYEON;
import static com.aibeauty.api.compat.CompatibilityScorerTest.TROUBLE_TONER;
import static com.aibeauty.api.compat.CompatibilityScorerTest.V1;
import static com.aibeauty.api.compat.CompatibilityScorerTest.WATER;
import static com.aibeauty.api.compat.CompatibilityScorerTest.line;
import static com.aibeauty.api.compat.CompatibilityScorerTest.product;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.aibeauty.api.compat.domain.Badge;
import com.aibeauty.api.compat.domain.CompatibilityScorer;
import com.aibeauty.api.compat.domain.ExclusionPolicy;
import com.aibeauty.api.compat.domain.ExclusionReason;
import com.aibeauty.api.compat.domain.ExclusionResult;
import com.aibeauty.api.compat.domain.ProductFacts;
import com.aibeauty.api.compat.domain.ScoringProfile;
import com.aibeauty.api.product.domain.SkinType;

/** 추천 제외 정책 (docs/scoring.md 제외 정책) */
class ExclusionPolicyTest {

	/** 확인 안 된 성분이 있는 상품 (데이터 부족) */
	static final ProductFacts PARTIAL = product(10, Set.of(SkinType.DRY), Set.of("DRYNESS"), 20000, false,
			line("정제수", WATER), line("알수없는성분", null));
	/** 기피 성분(향료)이 있으면서 데이터도 부족한 상품 */
	static final ProductFacts PARTIAL_WITH_FRAGRANCE = product(11, Set.of(), Set.of(), null, false, line("향료", FRAGRANCE),
			line("미확인", null));

	@Test
	@DisplayName("박지수: 기피 성분 → 관심 없어요 → 데이터 부족 순서로 빼고, 나머지는 넘겨받은 순서대로 후보")
	void excludesByReason() {
		ExclusionResult r = ExclusionPolicy.apply(JISU, List.of(MOISTURE_CREAM, TROUBLE_TONER, CALMING_SERUM, PARTIAL),
				Set.of(MOISTURE_CREAM.productId()));

		assertThat(r.candidates()).containsExactly(CALMING_SERUM);
		assertThat(r.counts()).isEqualTo(Map.of(ExclusionReason.AVOIDED_INGREDIENT, 1,
				ExclusionReason.NOT_INTERESTED, 1, ExclusionReason.INSUFFICIENT_DATA, 1));
		assertThat(r.excludedCount()).isEqualTo(3);
		assertThat(r.messages()).containsExactly("기피 성분이 포함된 제품 1개를 제외했어요", "관심 없어요 표시한 제품 1개를 제외했어요",
				"성분 정보가 부족한 제품 1개는 추천하지 않았어요");
	}

	@Test
	@DisplayName("여러 이유에 걸린 상품은 처음 걸린 이유 하나로만 센다")
	void countedOnce() {
		// 기피 + 관심 없어요 + 데이터 부족 → 기피 성분
		ExclusionResult all = ExclusionPolicy.apply(JISU, List.of(PARTIAL_WITH_FRAGRANCE),
				Set.of(PARTIAL_WITH_FRAGRANCE.productId()));
		assertThat(all.counts().get(ExclusionReason.AVOIDED_INGREDIENT)).isEqualTo(1);
		assertThat(all.excludedCount()).isEqualTo(1);

		// 관심 없어요 + 데이터 부족 → 관심 없어요
		ExclusionResult two = ExclusionPolicy.apply(HARIN, List.of(PARTIAL), Set.of(PARTIAL.productId()));
		assertThat(two.counts().get(ExclusionReason.NOT_INTERESTED)).isEqualTo(1);
		assertThat(two.counts().get(ExclusionReason.INSUFFICIENT_DATA)).isZero();
	}

	@Test
	@DisplayName("'확인 필요' 상품은 빼지 않는다 (김하린에게 트러블 토너는 11.11점이지만 후보로 남음)")
	void lowScoreStays() {
		assertThat(CompatibilityScorer.score(V1, HARIN, TROUBLE_TONER).badge()).isEqualTo(Badge.CHECK);
		ExclusionResult r = ExclusionPolicy.apply(HARIN, List.of(TROUBLE_TONER, MOISTURE_CREAM), Set.of());
		assertThat(r.candidates()).containsExactly(TROUBLE_TONER, MOISTURE_CREAM);
		assertThat(r.excludedCount()).isZero();
		assertThat(r.messages()).isEmpty();
	}

	@Test
	@DisplayName("모두 빠지면 후보 0개, 안내 문구는 이유별로 (0개인 이유는 문구 없음)")
	void allExcluded() {
		ScoringProfile avoidsWater = new ScoringProfile(SkinType.DRY, false, Map.of(), null, null, Map.of(),
				Map.of(WATER, "정제수"));
		ExclusionResult r = ExclusionPolicy.apply(avoidsWater, List.of(MOISTURE_CREAM, TROUBLE_TONER, PARTIAL), Set.of());
		assertThat(r.candidates()).isEmpty();
		assertThat(r.counts().get(ExclusionReason.AVOIDED_INGREDIENT)).isEqualTo(3);
		assertThat(r.messages()).containsExactly("기피 성분이 포함된 제품 3개를 제외했어요");
	}

	@Test
	@DisplayName("점수 계산기와 같은 기준: AVOID 배지면 기피 성분으로, (기피 없이) NO_DATA면 데이터 부족으로 빠진다")
	void consistentWithScorer() {
		List<ProductFacts> products = List.of(MOISTURE_CREAM, TROUBLE_TONER, CALMING_SERUM, PARTIAL, PARTIAL_WITH_FRAGRANCE,
				product(12, Set.of(), Set.of(), null, line("에탄올", ALCOHOL)));
		for (ScoringProfile profile : List.of(HARIN, SEOYEON, JISU)) {
			for (ProductFacts p : products) {
				Badge badge = CompatibilityScorer.score(V1, profile, p).badge();
				ExclusionResult r = ExclusionPolicy.apply(profile, List.of(p), Set.of());
				ExclusionReason expected = switch (badge) {
					case AVOID -> ExclusionReason.AVOIDED_INGREDIENT;
					case NO_DATA -> ExclusionReason.INSUFFICIENT_DATA;
					case GOOD, CHECK -> null;
				};
				if (expected == null) {
					assertThat(r.candidates()).as("%s / 상품 %d", badge, p.productId()).containsExactly(p);
				}
				else {
					assertThat(r.counts().get(expected)).as("%s / 상품 %d", badge, p.productId()).isEqualTo(1);
				}
			}
		}
	}

	@Test
	@DisplayName("빈 후보면 빈 결과, 이유별 개수는 모두 0으로 들어 있다")
	void empty() {
		ExclusionResult r = ExclusionPolicy.apply(HARIN, List.of(), Set.of());
		assertThat(r.candidates()).isEmpty();
		assertThat(r.counts()).hasSize(ExclusionReason.values().length).allSatisfy((reason, count) -> assertThat(count).isZero());
	}
}
