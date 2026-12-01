package com.aibeauty.api.trend.snapshot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 트렌드 점수와 순위 (FR-TRD-02·03). DB와 시간에 의존하지 않아 같은 입력이면 항상 같은 결과를 낸다.
 *
 * <ol>
 * <li>신호별 증가율 = (대상 주 값 ÷ 직전 평균 − 1) × 100. 직전 평균이 기준값보다 작으면 그 신호는 없음</li>
 * <li>신호 점수 = 증가율을 0~상한으로 자른 뒤 0~100점 (감소는 0점)</li>
 * <li>총점 = 있는 신호의 가중 평균. 없는 신호의 비중은 나머지 신호로 넘어간다. 신호가 하나도 없으면 순위에서 뺀다</li>
 * <li>순위 = 총점 → 검색 증가율 → 대상 ID 순. 지난주 순위와 비교해 변동을 붙인다</li>
 * </ol>
 */
public final class TrendCalculator {

	/** trend_snapshot_items 증가율 컬럼(numeric(9,3))에 들어가는 범위 */
	static final BigDecimal MAX_STORED_GROWTH = new BigDecimal("999999.999");
	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

	/**
	 * 한 신호의 대상 주 값과 직전 평균.
	 *
	 * @param recent 대상 주 값 (검색: 보정값, 서비스: 행동 수)
	 * @param baseAverage 직전 N주 평균
	 */
	public record Signal(BigDecimal recent, BigDecimal baseAverage) {
	}

	/** @param search 없으면 null (키워드 그룹 없음·수집 안 됨) */
	public record Input(long targetId, Signal search, Signal service) {
	}

	public enum RankChange {
		UP, DOWN, SAME, NEW
	}

	public record Item(long targetId, int rank, BigDecimal totalScore, BigDecimal searchGrowthRate,
			BigDecimal serviceGrowthRate, Integer previousRank, RankChange rankChange) {
	}

	private record Scored(long targetId, BigDecimal total, BigDecimal searchGrowth, BigDecimal serviceGrowth) {
	}

	private TrendCalculator() {
	}

	/**
	 * @param previousRanks 지난주 스냅샷의 대상 ID별 순위 (없으면 빈 맵 → 모두 NEW)
	 */
	public static List<Item> rank(TrendRule rule, Collection<Input> inputs, Map<Long, Integer> previousRanks) {
		List<Scored> scored = new ArrayList<>();
		for (Input input : inputs) {
			BigDecimal searchGrowth = growth(input.search(), rule.minSearchBase());
			BigDecimal serviceGrowth = growth(input.service(), rule.minServiceBase());
			BigDecimal weighted = BigDecimal.ZERO;
			int weights = 0;
			if (searchGrowth != null) {
				weighted = weighted.add(score(rule, searchGrowth).multiply(BigDecimal.valueOf(rule.searchWeight())));
				weights += rule.searchWeight();
			}
			if (serviceGrowth != null) {
				weighted = weighted.add(score(rule, serviceGrowth).multiply(BigDecimal.valueOf(rule.serviceWeight())));
				weights += rule.serviceWeight();
			}
			if (weights == 0) {
				continue;
			}
			scored.add(new Scored(input.targetId(), weighted.divide(BigDecimal.valueOf(weights), 3, RoundingMode.HALF_UP),
					searchGrowth, serviceGrowth));
		}
		scored.sort(Comparator.comparing(Scored::total, Comparator.reverseOrder())
			.thenComparing(Scored::searchGrowth, Comparator.nullsLast(Comparator.reverseOrder()))
			.thenComparingLong(Scored::targetId));

		List<Item> items = new ArrayList<>();
		for (int i = 0; i < Math.min(rule.maxItems(), scored.size()); i++) {
			Scored s = scored.get(i);
			int rank = i + 1;
			Integer previous = previousRanks.get(s.targetId());
			items.add(new Item(s.targetId(), rank, s.total(), stored(s.searchGrowth()), stored(s.serviceGrowth()), previous,
					change(previous, rank)));
		}
		return items;
	}

	/** (대상 주 ÷ 직전 평균 − 1) × 100, 소수 3자리. 신호가 없거나 직전 평균이 기준보다 작으면 null */
	static BigDecimal growth(Signal signal, BigDecimal minBase) {
		if (signal == null || signal.recent() == null || signal.baseAverage() == null
				|| signal.baseAverage().compareTo(minBase) < 0 || signal.baseAverage().signum() <= 0) {
			return null;
		}
		return signal.recent().subtract(signal.baseAverage()).multiply(HUNDRED)
			.divide(signal.baseAverage(), 3, RoundingMode.HALF_UP);
	}

	/** 0~상한으로 자른 증가율을 0~100점으로 */
	static BigDecimal score(TrendRule rule, BigDecimal growth) {
		BigDecimal clamped = growth.max(BigDecimal.ZERO).min(rule.growthCap());
		return clamped.multiply(HUNDRED).divide(rule.growthCap(), 6, RoundingMode.HALF_UP);
	}

	static RankChange change(Integer previous, int rank) {
		if (previous == null) {
			return RankChange.NEW;
		}
		return previous > rank ? RankChange.UP : previous < rank ? RankChange.DOWN : RankChange.SAME;
	}

	private static BigDecimal stored(BigDecimal growth) {
		return growth == null ? null : growth.min(MAX_STORED_GROWTH).max(MAX_STORED_GROWTH.negate());
	}
}
