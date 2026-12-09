package com.aibeauty.api.compat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.aibeauty.api.compat.domain.Badge;
import com.aibeauty.api.compat.domain.CompatResult;
import com.aibeauty.api.compat.domain.CompatibilityScorer;
import com.aibeauty.api.compat.domain.Factor;
import com.aibeauty.api.compat.domain.ProductFacts;
import com.aibeauty.api.compat.domain.ScoringProfile;
import com.aibeauty.api.compat.domain.ScoringRule;
import com.aibeauty.api.product.domain.SkinType;

/** 궁합 점수 계산기 (docs/scoring.md). 규칙은 V14의 v1.0과 같은 값 */
class CompatibilityScorerTest {

	static final ScoringRule V1 = new ScoringRule(1, "v1.0", new ScoringRule.Weights(35, 25, 20, 10, 10),
			new ScoringRule.Thresholds(70, 40, 70, 0.2, 50, 10, 0.5));

	// 성분 ID
	static final long WATER = 1, HYALURONIC = 100, PANTHENOL = 102, CERAMIDE = 103, FRAGRANCE = 200, ALCOHOL = 201;

	// 상품
	static final ProductFacts MOISTURE_CREAM = product(1, Set.of(SkinType.DRY, SkinType.NORMAL), Set.of("DRYNESS"), 25000,
			line("정제수", WATER), line("소듐하이알루로네이트", HYALURONIC), line("판테놀", PANTHENOL));
	static final ProductFacts TROUBLE_TONER = product(2, Set.of(SkinType.OILY, SkinType.COMBINATION),
			Set.of("TROUBLE", "OILINESS"), 18000, line("정제수", WATER), line("Fragrance", FRAGRANCE));
	static final ProductFacts CALMING_SERUM = product(3, Set.of(SkinType.values()), Set.of("REDNESS"), 40000,
			line("판테놀", PANTHENOL), line("세라마이드엔피", CERAMIDE));

	// 기획서 페르소나
	static final ScoringProfile HARIN = new ScoringProfile(SkinType.DRY, false, ordered("DRYNESS", "건조"), 10000, 30000,
			ordered(HYALURONIC, "히알루론산"), Map.of());
	static final ScoringProfile SEOYEON = new ScoringProfile(SkinType.OILY, false,
			ordered("TROUBLE", "트러블", "OILINESS", "유분"), null, null, Map.of(), Map.of());
	static final ScoringProfile JISU = new ScoringProfile(SkinType.COMBINATION, true, ordered("REDNESS", "붉은기"), null, null,
			ordered(PANTHENOL, "판테놀", CERAMIDE, "세라마이드엔피"), ordered(FRAGRANCE, "향료", ALCOHOL, "에탄올"));

	@Nested
	@DisplayName("페르소나별로 다른 결과 (기획서 5주차 완료 기준: 프로필별로 다른 결과와 근거)")
	class Personas {

		@Test
		@DisplayName("김하린(건성·건조, 예산 1~3만, 선호 1개): 수분 크림은 잘 맞아요 93.33점")
		void harinMoistureCream() {
			CompatResult r = CompatibilityScorer.score(V1, HARIN, MOISTURE_CREAM);
			// (35×100 + 25×100 + 20×70 + 10×100) / 90 = 93.33 (리뷰는 빠짐)
			assertThat(r.badge()).isEqualTo(Badge.GOOD);
			assertThat(r.totalScore()).isEqualTo(93.33);
			assertThat(r.reason()).isEqualTo("선택하신 고민(건조)과 관련된 특징을 내세운 제품이에요");
			assertThat(factor(r, Factor.PREFERRED).message()).isEqualTo("선호 성분 1개가 들어 있어요 (히알루론산)");
			assertThat(factor(r, Factor.PRICE).message()).isEqualTo("설정하신 예산 안이에요");
			assertThat(factor(r, Factor.REVIEW).available()).isFalse();
		}

		@Test
		@DisplayName("김하린: 트러블 토너는 확인 필요, 이유는 점수를 가장 많이 깎은 고민 항목")
		void harinTroubleToner() {
			CompatResult r = CompatibilityScorer.score(V1, HARIN, TROUBLE_TONER);
			// (35×0 + 25×0 + 20×0 + 10×100) / 90 = 11.11
			assertThat(r.badge()).isEqualTo(Badge.CHECK);
			assertThat(r.totalScore()).isEqualTo(11.11);
			assertThat(r.reason()).isEqualTo("선택하신 고민(건조)과 관련된 특징은 없어요");
			assertThat(factor(r, Factor.SKIN_TYPE).message()).isEqualTo("건성 피부용으로 분류되지 않았어요 (적합: 지성·복합성)");
		}

		@Test
		@DisplayName("이서연(지성·트러블·유분, 예산·선호 없음): 트러블 토너는 100점, 수분 크림은 0점")
		void seoyeon() {
			CompatResult toner = CompatibilityScorer.score(V1, SEOYEON, TROUBLE_TONER);
			// 선호·가격·리뷰가 빠져 고민(35)+타입(25)=60으로 다시 나눈다
			assertThat(toner.badge()).isEqualTo(Badge.GOOD);
			assertThat(toner.totalScore()).isEqualTo(100.0);
			assertThat(factor(toner, Factor.PREFERRED).message()).isEqualTo("등록한 선호 성분이 없어 반영하지 않았어요");
			assertThat(factor(toner, Factor.PRICE).message()).isEqualTo("예산을 정하지 않아 반영하지 않았어요");

			CompatResult cream = CompatibilityScorer.score(V1, SEOYEON, MOISTURE_CREAM);
			assertThat(cream.badge()).isEqualTo(Badge.CHECK);
			assertThat(cream.totalScore()).isEqualTo(0.0);
		}

		@Test
		@DisplayName("박지수(민감·기피 2개): 향료가 든 토너는 점수와 관계없이 기피 성분 포함, 표기 이름도 알려준다")
		void jisuAvoided() {
			CompatResult r = CompatibilityScorer.score(V1, JISU, TROUBLE_TONER);
			assertThat(r.badge()).isEqualTo(Badge.AVOID);
			assertThat(r.totalScore()).isNull();
			assertThat(r.reason()).isEqualTo("기피 성분 향료(Fragrance)이(가) 들어 있어요");
			assertThat(r.avoided()).containsExactly(new CompatResult.AvoidedHit(FRAGRANCE, "향료", "Fragrance"));
			assertThat(r.notices()).isEmpty(); // 이미 기피 성분을 등록했으므로 안내 없음
		}

		@Test
		@DisplayName("박지수: 진정 세럼은 고민·타입·선호 2개가 모두 맞아 100점")
		void jisuCalmingSerum() {
			CompatResult r = CompatibilityScorer.score(V1, JISU, CALMING_SERUM);
			assertThat(r.badge()).isEqualTo(Badge.GOOD);
			assertThat(r.totalScore()).isEqualTo(100.0);
			assertThat(factor(r, Factor.PREFERRED).message()).isEqualTo("선호 성분 2개가 들어 있어요 (판테놀, 세라마이드엔피)");
		}
	}

	@Nested
	@DisplayName("판정 순서와 데이터 부족")
	class Order {

		@Test
		@DisplayName("확인 안 된 성분이 있으면 데이터 부족 (숨은 기피 성분이 있을 수 있음)")
		void unmatchedIsNoData() {
			ProductFacts partial = product(9, Set.of(SkinType.DRY), Set.of("DRYNESS"), 20000, false, line("정제수", WATER),
					line("알수없는성분", null));
			CompatResult r = CompatibilityScorer.score(V1, HARIN, partial);
			assertThat(r.badge()).isEqualTo(Badge.NO_DATA);
			assertThat(r.totalScore()).isNull();
			assertThat(r.reason()).isEqualTo("성분 정보가 부족해 궁합을 판단하지 않았어요");
		}

		@Test
		@DisplayName("확인된 기피 성분이 있으면 데이터가 부족해도 기피 성분 포함이 먼저")
		void avoidedBeatsNoData() {
			ProductFacts partial = product(9, Set.of(), Set.of(), null, false, line("향료", FRAGRANCE), line("미확인", null));
			assertThat(CompatibilityScorer.score(V1, JISU, partial).badge()).isEqualTo(Badge.AVOID);
		}

		@Test
		@DisplayName("같은 기피 성분이 여러 줄이면 한 번만, 여러 개면 '외 N개'")
		void multipleAvoided() {
			ProductFacts p = product(9, Set.of(), Set.of(), null, line("향료", FRAGRANCE), line("Parfum", FRAGRANCE),
					line("에탄올", ALCOHOL));
			CompatResult r = CompatibilityScorer.score(V1, JISU, p);
			assertThat(r.avoided()).hasSize(2);
			assertThat(r.reason()).isEqualTo("기피 성분 향료 외 1개가 들어 있어요");
		}
	}

	@Nested
	@DisplayName("경계값")
	class Boundaries {

		/** 선호 성분 항목만 남게(가중치 40) 만든 규칙: 점수 = 선호 1개일 때 점수 */
		ScoringRule onlyPreferred(double preferredOne) {
			return new ScoringRule(9, "test", new ScoringRule.Weights(0, 0, 40, 0, 0),
					new ScoringRule.Thresholds(70, 40, preferredOne, 0.2, 50, 10, 0.5));
		}

		@Test
		@DisplayName("70점이면 잘 맞아요, 69.99점이면 확인 필요 / 남은 가중치가 정확히 40이면 점수로 판정")
		void goodThreshold() {
			assertThat(CompatibilityScorer.score(onlyPreferred(70), HARIN, MOISTURE_CREAM).badge()).isEqualTo(Badge.GOOD);
			assertThat(CompatibilityScorer.score(onlyPreferred(69.99), HARIN, MOISTURE_CREAM).badge()).isEqualTo(Badge.CHECK);
		}

		@Test
		@DisplayName("남은 가중치가 40 미만(가격만 남음)이면 점수와 관계없이 확인 필요")
		void tooLittleInformation() {
			ScoringProfile budgetOnly = new ScoringProfile(SkinType.DRY, false, Map.of(), 10000, 30000, Map.of(), Map.of());
			ProductFacts untagged = product(9, Set.of(), Set.of(), 20000, line("정제수", WATER));
			CompatResult r = CompatibilityScorer.score(V1, budgetOnly, untagged);
			assertThat(r.badge()).isEqualTo(Badge.CHECK);
			assertThat(r.totalScore()).isEqualTo(100.0);
			assertThat(r.reason()).isEqualTo("판단할 정보가 적어 확인이 필요해요");
		}

		@Test
		@DisplayName("가격: 예산 안 100, 20% 이내로 벗어나면 50, 그 밖은 0 (위·아래 모두)")
		void price() {
			ScoringProfile budget = new ScoringProfile(SkinType.DRY, false, Map.of(), 10000, 20000, Map.of(), Map.of());
			assertThat(priceScore(budget, 20000)).isEqualTo(100);
			assertThat(priceScore(budget, 24000)).isEqualTo(50);
			assertThat(priceScore(budget, 24001)).isEqualTo(0);
			assertThat(priceScore(budget, 8000)).isEqualTo(50);
			assertThat(priceScore(budget, 7999)).isEqualTo(0);
			ScoringProfile maxOnly = new ScoringProfile(SkinType.DRY, false, Map.of(), null, 20000, Map.of(), Map.of());
			assertThat(priceScore(maxOnly, 1000)).isEqualTo(100);
		}

		@Test
		@DisplayName("리뷰: 10건 미만이면 가중치 절반과 '참고용', 10건 이상이면 그대로")
		void reviewSamples() {
			ProductFacts few = withReview(MOISTURE_CREAM, new ProductFacts.ReviewTrend(5, 0.8));
			CompatResult.FactorScore small = factor(CompatibilityScorer.score(V1, HARIN, few), Factor.REVIEW);
			assertThat(small.weight()).isEqualTo(5);
			assertThat(small.score()).isEqualTo(80);
			assertThat(small.message()).isEqualTo("내 고민을 언급한 리뷰 5건 중 긍정이 80%예요 (표본이 적어 참고용이에요)");

			ProductFacts many = withReview(MOISTURE_CREAM, new ProductFacts.ReviewTrend(12, 0.5));
			assertThat(factor(CompatibilityScorer.score(V1, HARIN, many), Factor.REVIEW).weight()).isEqualTo(10);
		}

		@Test
		@DisplayName("고민 일부만 겹치면 비율만큼 (2개 중 1개 = 50점)")
		void partialConcern() {
			CompatResult.FactorScore f = factor(CompatibilityScorer.score(V1, SEOYEON,
					product(9, Set.of(SkinType.OILY), Set.of("TROUBLE"), null, line("정제수", WATER))), Factor.CONCERN);
			assertThat(f.score()).isEqualTo(50);
			assertThat(f.message()).isEqualTo("선택하신 고민 중 트러블과(와) 관련된 특징을 내세운 제품이에요");
		}
	}

	@Test
	@DisplayName("민감한 편인데 기피 성분이 없으면 등록을 권하는 안내 (점수에는 반영하지 않음)")
	void sensitiveNotice() {
		ScoringProfile sensitive = new ScoringProfile(SkinType.DRY, true, ordered("DRYNESS", "건조"), 10000, 30000,
				ordered(HYALURONIC, "히알루론산"), Map.of());
		CompatResult r = CompatibilityScorer.score(V1, sensitive, MOISTURE_CREAM);
		assertThat(r.notices()).containsExactly("민감한 편이라면 피하고 싶은 성분을 등록해 보세요. 그 성분이 든 제품을 알려드려요.");
		assertThat(r.totalScore()).isEqualTo(CompatibilityScorer.score(V1, HARIN, MOISTURE_CREAM).totalScore());
	}

	@Test
	@DisplayName("같은 규칙·프로필·상품이면 늘 같은 결과 (재현성 FR-REC-07)")
	void deterministic() {
		assertThat(CompatibilityScorer.score(V1, JISU, CALMING_SERUM)).isEqualTo(CompatibilityScorer.score(V1, JISU, CALMING_SERUM));
		assertThat(CompatibilityScorer.score(V1, SEOYEON, TROUBLE_TONER).factors())
			.extracting(CompatResult.FactorScore::factor)
			.containsExactly(Factor.values());
	}

	// --- 테스트 데이터 ---------------------------------------------------------

	static ProductFacts product(long id, Set<SkinType> types, Set<String> concerns, Integer price, ProductFacts.Line... lines) {
		return product(id, types, concerns, price, true, lines);
	}

	static ProductFacts product(long id, Set<SkinType> types, Set<String> concerns, Integer price, boolean sufficient,
			ProductFacts.Line... lines) {
		return new ProductFacts(id, types, concerns, List.of(lines), price, sufficient, null);
	}

	static ProductFacts withReview(ProductFacts p, ProductFacts.ReviewTrend review) {
		return new ProductFacts(p.productId(), p.skinTypes(), p.concernCodes(), p.ingredients(), p.price(), p.dataSufficient(),
				review);
	}

	static ProductFacts.Line line(String raw, Long id) {
		return new ProductFacts.Line(raw, id);
	}

	@SuppressWarnings("unchecked")
	static <K> Map<K, String> ordered(Object... keyValues) {
		Map<K, String> map = new LinkedHashMap<>();
		for (int i = 0; i < keyValues.length; i += 2) map.put((K) keyValues[i], (String) keyValues[i + 1]);
		return map;
	}

	static CompatResult.FactorScore factor(CompatResult r, Factor factor) {
		return r.factors().stream().filter(f -> f.factor() == factor).findFirst().orElseThrow();
	}

	static double priceScore(ScoringProfile profile, int price) {
		return factor(CompatibilityScorer.score(V1, profile, product(9, Set.of(), Set.of(), price, line("정제수", WATER))),
				Factor.PRICE).score();
	}
}
