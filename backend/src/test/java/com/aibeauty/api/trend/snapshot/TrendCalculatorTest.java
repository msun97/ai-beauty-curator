package com.aibeauty.api.trend.snapshot;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.aibeauty.api.trend.snapshot.TrendCalculator.Input;
import com.aibeauty.api.trend.snapshot.TrendCalculator.Item;
import com.aibeauty.api.trend.snapshot.TrendCalculator.RankChange;
import com.aibeauty.api.trend.snapshot.TrendCalculator.Signal;

/** 트렌드 점수 산정 단위 테스트 (NFR-MNT-01) */
class TrendCalculatorTest {

	static final TrendRule V1 = TrendRule.V1;

	static Signal signal(String recent, String base) {
		return new Signal(new BigDecimal(recent), new BigDecimal(base));
	}

	@Test
	@DisplayName("증가율은 (대상 주 ÷ 직전 평균 − 1) × 100, 직전 평균이 기준보다 작으면 신호 없음")
	void growth() {
		assertThat(TrendCalculator.growth(signal("13.2", "10"), V1.minSearchBase())).isEqualByComparingTo("32");
		assertThat(TrendCalculator.growth(signal("5", "10"), V1.minSearchBase())).isEqualByComparingTo("-50");
		assertThat(TrendCalculator.growth(signal("1", "3"), V1.minSearchBase())).isEqualTo(new BigDecimal("-66.667"));
		assertThat(TrendCalculator.growth(signal("50", "0.9"), V1.minSearchBase())).isNull();
		assertThat(TrendCalculator.growth(signal("20", "4"), V1.minServiceBase())).isNull();
		assertThat(TrendCalculator.growth(null, V1.minSearchBase())).isNull();
	}

	@Test
	@DisplayName("신호 점수: 감소는 0점, 상한(200%) 이상은 100점, 그 사이는 비례")
	void score() {
		assertThat(TrendCalculator.score(V1, new BigDecimal("-30"))).isEqualByComparingTo("0");
		assertThat(TrendCalculator.score(V1, new BigDecimal("50"))).isEqualByComparingTo("25");
		assertThat(TrendCalculator.score(V1, new BigDecimal("200"))).isEqualByComparingTo("100");
		assertThat(TrendCalculator.score(V1, new BigDecimal("900"))).isEqualByComparingTo("100");
	}

	@Test
	@DisplayName("두 신호가 있으면 검색 70 / 서비스 30 가중 평균")
	void weightedWhenBothSignals() {
		// 검색 +100% → 50점, 서비스 +200% → 100점 → (50×70 + 100×30) / 100 = 65
		List<Item> items = TrendCalculator.rank(V1, List.of(new Input(1, signal("20", "10"), signal("30", "10"))), Map.of());

		assertThat(items).singleElement().satisfies(item -> {
			assertThat(item.totalScore()).isEqualByComparingTo("65");
			assertThat(item.searchGrowthRate()).isEqualByComparingTo("100");
			assertThat(item.serviceGrowthRate()).isEqualByComparingTo("200");
		});
	}

	@Test
	@DisplayName("서비스 신호가 없으면 비중이 검색으로 넘어가고, 신호가 하나도 없으면 순위에서 빠진다")
	void redistributesMissingWeight() {
		List<Item> items = TrendCalculator.rank(V1, List.of(
				new Input(1, signal("20", "10"), signal("10", "2")), // 서비스 직전 평균 2건 < 5건 → 검색만
				new Input(2, null, signal("30", "10")), // 검색 없음 → 서비스만 (+200% → 100점)
				new Input(3, signal("50", "0.5"), null)), // 검색 직전 평균이 작아 신호 없음 → 제외
				Map.of());

		assertThat(items).extracting(Item::targetId).containsExactly(2L, 1L);
		assertThat(items.get(0).totalScore()).isEqualByComparingTo("100");
		assertThat(items.get(0).searchGrowthRate()).isNull();
		assertThat(items.get(1).totalScore()).isEqualByComparingTo("50");
		assertThat(items.get(1).serviceGrowthRate()).isNull();
	}

	@Test
	@DisplayName("같은 총점이면 검색 증가율, 그다음 대상 ID 순")
	void tieBreak() {
		// 셋 다 상한 이상이라 100점. 검색 증가율은 3 > 1 = 2
		List<Item> items = TrendCalculator.rank(V1, List.of(
				new Input(2, signal("40", "10"), null),
				new Input(1, signal("40", "10"), null),
				new Input(3, signal("90", "10"), null)), Map.of());

		assertThat(items).extracting(Item::targetId).containsExactly(3L, 1L, 2L);
		assertThat(items).extracting(Item::rank).containsExactly(1, 2, 3);
	}

	@Test
	@DisplayName("지난주 순위와 비교해 상승·하락·유지·신규")
	void rankChange() {
		List<Item> items = TrendCalculator.rank(V1, List.of(
				new Input(1, signal("40", "10"), null), // 1위, 지난주 3위 → UP
				new Input(2, signal("30", "10"), null), // 2위, 지난주 2위 → SAME
				new Input(3, signal("20", "10"), null), // 3위, 지난주 1위 → DOWN
				new Input(4, signal("15", "10"), null)), // 4위, 지난주 없음 → NEW
				Map.of(1L, 3, 2L, 2, 3L, 1));

		assertThat(items).extracting(Item::rankChange)
			.containsExactly(RankChange.UP, RankChange.SAME, RankChange.DOWN, RankChange.NEW);
		assertThat(items).extracting(Item::previousRank).containsExactly(3, 2, 1, null);
	}

	@Test
	@DisplayName("최대 순위까지만 남기고, 저장 범위를 넘는 증가율은 잘라 둔다")
	void limitsAndClampsStoredGrowth() {
		TrendRule two = new TrendRule("test", 70, 30, 4, new BigDecimal("200"), new BigDecimal("1"), new BigDecimal("5"), 2);
		List<Item> items = TrendCalculator.rank(two, List.of(
				new Input(1, signal("100000000", "1"), null),
				new Input(2, signal("30", "10"), null),
				new Input(3, signal("20", "10"), null)), Map.of());

		assertThat(items).hasSize(2);
		assertThat(items.get(0).searchGrowthRate()).isEqualByComparingTo(TrendCalculator.MAX_STORED_GROWTH);
	}

	@Test
	@DisplayName("같은 입력이면 입력 순서와 관계없이 같은 결과")
	void deterministic() {
		List<Input> inputs = List.of(new Input(1, signal("40", "10"), signal("12", "10")),
				new Input(2, signal("30", "10"), null), new Input(3, signal("25", "10"), signal("40", "10")));
		List<Input> reversed = inputs.reversed();

		assertThat(TrendCalculator.rank(V1, reversed, Map.of(2L, 1))).isEqualTo(TrendCalculator.rank(V1, inputs, Map.of(2L, 1)));
	}
}
