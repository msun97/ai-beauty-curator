package com.aibeauty.api.trend.query;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import org.springframework.stereotype.Service;

import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.product.api.dto.ResProductCardDTO;
import com.aibeauty.api.product.application.ProductCard;
import com.aibeauty.api.product.application.ProductCardQuery;
import com.aibeauty.api.trend.api.dto.ResTrendBasisDTO;
import com.aibeauty.api.trend.api.dto.ResTrendCriteriaDTO;
import com.aibeauty.api.trend.api.dto.ResTrendIngredientDTO;
import com.aibeauty.api.trend.api.dto.ResTrendPageDTO;
import com.aibeauty.api.trend.api.dto.ResTrendProductDTO;
import com.aibeauty.api.trend.api.dto.ResTrendRankDTO;
import com.aibeauty.api.trend.snapshot.TrendRule;
import com.aibeauty.api.trend.snapshot.TrendSnapshotService;
import com.aibeauty.api.trend.snapshot.TrendTarget;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 트렌드 피드·랭킹·산정 기준 조회 (FR-TRD-01·02·04, docs/trend.md 3장).
 *
 * <ul>
 * <li>snapshotId를 받으면 그 스냅샷에서 이어서 준다. 페이지를 넘기는 사이 새 스냅샷이 생겨도 순위가 섞이지 않는다.</li>
 * <li>최근 스냅샷이 지난주 것이 아니면 delayed로 알린다 (NFR-REL-03).</li>
 * </ul>
 */
@Service
public class TrendService {

	private final TrendQuery trendQuery;
	private final ProductCardQuery productCardQuery;
	private final JsonMapper jsonMapper;
	private final Clock clock;

	public TrendService(TrendQuery trendQuery, ProductCardQuery productCardQuery, JsonMapper jsonMapper, Clock clock) {
		this.trendQuery = trendQuery;
		this.productCardQuery = productCardQuery;
		this.jsonMapper = jsonMapper;
		this.clock = clock;
	}

	public ResTrendPageDTO<ResTrendProductDTO> products(Long snapshotId, int page, int size) {
		return snapshot(TrendTarget.PRODUCT, snapshotId)
			.map(snapshot -> {
				List<TrendRankRow> rows = trendQuery.products(snapshot.id(), page, size);
				Map<Long, ProductCard> cards = productCardQuery.findByIds(rows.stream().map(TrendRankRow::targetId).toList());
				// 순위를 읽은 뒤 숨겨진 상품은 카드가 없어 빠진다
				List<TrendRankRow> visible = rows.stream().filter(row -> cards.containsKey(row.targetId())).toList();
				return page(snapshot, rows.size() > size, page, size, visible.stream().limit(size)
					.map(row -> new ResTrendProductDTO(ResTrendRankDTO.from(row),
							ResProductCardDTO.from(cards.get(row.targetId()))))
					.toList());
			})
			.orElseGet(() -> empty(page, size));
	}

	public ResTrendPageDTO<ResTrendIngredientDTO> ingredients(Long snapshotId, int page, int size) {
		return snapshot(TrendTarget.INGREDIENT, snapshotId)
			.map(snapshot -> {
				List<TrendIngredientRow> rows = trendQuery.ingredients(snapshot.id(), page, size);
				return page(snapshot, rows.size() > size, page, size,
						rows.stream().limit(size).map(ResTrendIngredientDTO::from).toList());
			})
			.orElseGet(() -> empty(page, size));
	}

	/** 화면에 보이는 상품 순위를 만든 기준. 스냅샷이 없으면 현재 산정 방식 */
	public ResTrendCriteriaDTO criteria() {
		return trendQuery.latest(TrendTarget.PRODUCT)
			.map(snapshot -> criteria(snapshot.methodVersion(), jsonMapper.readTree(snapshot.weights())))
			.orElseGet(() -> criteria(TrendRule.V1));
	}

	private Optional<TrendSnapshotRef> snapshot(TrendTarget target, Long snapshotId) {
		if (snapshotId == null) {
			return trendQuery.latest(target);
		}
		return Optional.of(trendQuery.find(target, snapshotId)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "trendSnapshotId=" + snapshotId)));
	}

	private <T> ResTrendPageDTO<T> page(TrendSnapshotRef snapshot, boolean hasNext, int page, int size, List<T> items) {
		boolean delayed = snapshot.periodStart().isBefore(TrendSnapshotService.lastWeekStart(clock));
		ResTrendBasisDTO basis = new ResTrendBasisDTO(snapshot.id(), snapshot.periodStart(), snapshot.periodEnd(),
				snapshot.methodVersion(), delayed);
		return new ResTrendPageDTO<>(basis, items, page, size, hasNext);
	}

	private static <T> ResTrendPageDTO<T> empty(int page, int size) {
		return new ResTrendPageDTO<>(null, List.of(), page, size, false);
	}

	private static ResTrendCriteriaDTO criteria(TrendRule rule) {
		return new ResTrendCriteriaDTO(rule.methodVersion(), rule.searchWeight(), rule.serviceWeight(), rule.baseWeeks(),
				rule.growthCap(), rule.minSearchBase(), rule.minServiceBase(), rule.maxItems());
	}

	private static ResTrendCriteriaDTO criteria(String methodVersion, JsonNode weights) {
		Function<String, BigDecimal> decimal = name -> weights.get(name).decimalValue();
		return new ResTrendCriteriaDTO(methodVersion, weights.get("search").intValue(), weights.get("service").intValue(),
				weights.get("baseWeeks").intValue(), decimal.apply("growthCap"), decimal.apply("minSearchBase"),
				decimal.apply("minServiceBase"), weights.get("maxItems").intValue());
	}
}
