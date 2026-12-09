package com.aibeauty.api.trend.snapshot;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.trend.collection.TrendCollectionService;
import com.aibeauty.api.trend.snapshot.TrendSnapshotService.Result;

/**
 * 주간 트렌드 스냅샷 (FR-TRD-02·03, NFR-REL-03).
 * 다른 테스트의 수집·행동 데이터와 섞이지 않도록 테스트마다 서로 다른 2025년 주를 쓴다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
class TrendSnapshotIntegrationTest {

	static final TrendRule V1 = TrendRule.V1;

	@Autowired
	TrendSnapshotService service;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	@DisplayName("검색만 있으면 검색 비중 100%로 순위를 매기고, 숨긴 상품·직전 값이 작은 상품은 뺀다. 산정 방식과 가중치를 함께 저장")
	void searchOnlyProductSnapshot() {
		LocalDate week = LocalDate.of(2025, 3, 3);
		long batch = batch(week.minusWeeks(4), week.plusDays(6), "SUCCESS");
		long a = product("ACTIVE");
		long b = product("ACTIVE");
		long hidden = product("HIDDEN");
		long small = product("ACTIVE");
		series(productGroup(a), batch, week, "10", "13.2"); // +32% → 16점
		series(productGroup(b), batch, week, "10", "30"); // +200% → 100점
		series(productGroup(hidden), batch, week, "10", "90");
		series(productGroup(small), batch, week, "0.5", "50"); // 직전 평균 0.5 < 1 → 신호 없음

		Result result = service.create(V1, TrendTarget.PRODUCT, week).orElseThrow();

		Map<String, Object> snapshot = jdbc.queryForMap("SELECT * FROM trend_snapshots WHERE id = ?", result.snapshotId());
		assertThat(snapshot.get("method_version")).isEqualTo("1.0");
		assertThat(snapshot.get("period_end").toString()).isEqualTo("2025-03-09");
		assertThat(snapshot.get("weights").toString()).contains("\"search\": 70", "\"service\": 30", "\"baseWeeks\": 4");

		List<Map<String, Object>> items = items(result.snapshotId(), "product_id");
		assertThat(items).extracting(i -> ((Number) i.get("product_id")).longValue()).containsExactly(b, a);
		assertThat((BigDecimal) items.get(0).get("total_score")).isEqualByComparingTo("100");
		assertThat((BigDecimal) items.get(1).get("total_score")).isEqualByComparingTo("16");
		assertThat((BigDecimal) items.get(1).get("search_growth_rate")).isEqualByComparingTo("32");
		assertThat(items.get(1).get("service_growth_rate")).isNull();
		assertThat(items).extracting(i -> i.get("rank_change")).containsOnly("NEW");
	}

	@Test
	@DisplayName("두 신호를 70/30으로 합산하고, 같은 사람의 같은 행동은 한 주에 한 번만 센다")
	void combinesServiceSignalWithDedup() {
		LocalDate week = LocalDate.of(2025, 4, 7);
		long batch = batch(week.minusWeeks(4), week.plusDays(6), "SUCCESS");
		long product = product("ACTIVE");
		series(productGroup(product), batch, week, "10", "20"); // 검색 +100% → 50점
		for (int w = 1; w <= 4; w++) {
			for (int i = 0; i < 5; i++) {
				action(UUID.randomUUID(), product, "VIEW", week.minusWeeks(w)); // 직전 주마다 5건 → 평균 5
			}
		}
		for (int i = 0; i < 13; i++) {
			action(UUID.randomUUID(), product, "VIEW", week);
		}
		UUID repeater = UUID.randomUUID();
		for (int i = 0; i < 10; i++) {
			action(repeater, product, "VIEW", week); // 10번 봐도 1건
		}
		action(repeater, product, "BOOKMARK", week); // 종류가 다르면 따로 1건 → 대상 주 15건, +200% → 100점

		Result result = service.create(V1, TrendTarget.PRODUCT, week).orElseThrow();

		Map<String, Object> item = items(result.snapshotId(), "product_id").getFirst();
		assertThat((BigDecimal) item.get("service_growth_rate")).isEqualByComparingTo("200");
		assertThat((BigDecimal) item.get("search_growth_rate")).isEqualByComparingTo("100");
		assertThat((BigDecimal) item.get("total_score")).isEqualByComparingTo("65");
	}

	@Test
	@DisplayName("지난주 스냅샷과 비교해 상승·하락·신규를 붙인다")
	void rankChangeAgainstPreviousWeek() {
		LocalDate week1 = LocalDate.of(2025, 5, 5);
		LocalDate week2 = week1.plusWeeks(1);
		long batch = batch(week1.minusWeeks(4), week2.plusDays(6), "SUCCESS");
		long p1 = product("ACTIVE");
		long p2 = product("ACTIVE");
		long p3 = product("ACTIVE");
		long g1 = productGroup(p1);
		long g2 = productGroup(p2);
		long g3 = productGroup(p3);
		for (int w = 4; w >= 1; w--) {
			data(g1, batch, week1.minusWeeks(w), "10");
			data(g2, batch, week1.minusWeeks(w), "10");
			if (w <= 3) {
				data(g3, batch, week1.minusWeeks(w), "10"); // 1주차에는 직전 4주가 다 없어 순위에 없음
			}
		}
		data(g1, batch, week1, "25"); // 1주차: p1 +150% (1위), p2 +100% (2위)
		data(g2, batch, week1, "20");
		data(g3, batch, week1, "10");
		data(g1, batch, week2, "15"); // 2주차: p2 +140% (1위), p3 +20% (2위), p1 +9% (3위)
		data(g2, batch, week2, "30");
		data(g3, batch, week2, "12");

		service.create(V1, TrendTarget.PRODUCT, week1).orElseThrow();
		Result second = service.create(V1, TrendTarget.PRODUCT, week2).orElseThrow();

		List<Map<String, Object>> items = items(second.snapshotId(), "product_id");
		assertThat(items).extracting(i -> ((Number) i.get("product_id")).longValue()).containsExactly(p2, p3, p1);
		assertThat(items).extracting(i -> i.get("rank_change")).containsExactly("UP", "NEW", "DOWN");
		assertThat(items).extracting(i -> i.get("previous_rank") == null ? null : ((Number) i.get("previous_rank")).intValue())
			.containsExactly(2, null, 1);
	}

	@Test
	@DisplayName("대상 주를 담은 수집(SUCCESS·PARTIAL)이 없으면 스냅샷을 만들지 않는다")
	void skipsWithoutCollection() {
		LocalDate week = LocalDate.of(2025, 6, 2);
		long product = product("ACTIVE");
		long failed = batch(week.minusWeeks(4), week.plusDays(6), "FAILED");
		series(productGroup(product), failed, week, "10", "30");

		assertThat(service.create(V1, TrendTarget.PRODUCT, week)).isEmpty();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM trend_snapshots WHERE period_start = ?", Long.class, week))
			.isZero();
	}

	@Test
	@DisplayName("같은 주를 다시 만들면 바꿔 쓰고, 여러 배치가 있으면 대상 주를 담은 가장 최근 배치 안의 값끼리 비교한다")
	void replacesAndUsesLatestBatch() {
		LocalDate week = LocalDate.of(2025, 7, 7);
		long product = product("ACTIVE");
		long group = productGroup(product);
		long older = batch(week.minusWeeks(4), week.plusDays(6), "SUCCESS");
		series(group, older, week, "10", "30"); // 예전 배치: +200%
		Result first = service.create(V1, TrendTarget.PRODUCT, week).orElseThrow();
		assertThat((BigDecimal) items(first.snapshotId(), "product_id").getFirst().get("search_growth_rate"))
			.isEqualByComparingTo("200");

		long newer = batch(week.minusWeeks(4), week.plusDays(6), "PARTIAL");
		series(group, newer, week, "40", "50"); // 다시 수집한 배치: +25%
		Result second = service.create(V1, TrendTarget.PRODUCT, week).orElseThrow();

		assertThat(jdbc.queryForObject("SELECT count(*) FROM trend_snapshots WHERE target_type = 'PRODUCT' AND period_start = ?",
				Long.class, week)).isEqualTo(1);
		assertThat(second.snapshotId()).isNotEqualTo(first.snapshotId());
		assertThat((BigDecimal) items(second.snapshotId(), "product_id").getFirst().get("search_growth_rate"))
			.isEqualByComparingTo("25");
	}

	@Test
	@DisplayName("성분도 같은 방식으로 성분 스냅샷을 만든다")
	void ingredientSnapshot() {
		LocalDate week = LocalDate.of(2025, 8, 4);
		long batch = batch(week.minusWeeks(4), week.plusDays(6), "SUCCESS");
		long ingredient = ingredient();
		series(ingredientGroup(ingredient), batch, week, "10", "15");

		Result result = service.create(V1, TrendTarget.INGREDIENT, week).orElseThrow();

		Map<String, Object> item = items(result.snapshotId(), "ingredient_id").getFirst();
		assertThat(((Number) item.get("ingredient_id")).longValue()).isEqualTo(ingredient);
		assertThat(item.get("product_id")).isNull();
		assertThat((BigDecimal) item.get("search_growth_rate")).isEqualByComparingTo("50");
		assertThat(jdbc.queryForObject("SELECT target_type FROM trend_snapshots WHERE id = ?", String.class,
				result.snapshotId())).isEqualTo("INGREDIENT");
	}

	// --- 도움 함수 ---------------------------------------------------------------

	/** 직전 4주는 base, 대상 주는 recent */
	void series(long group, long batch, LocalDate week, String base, String recent) {
		for (int w = 1; w <= 4; w++) {
			data(group, batch, week.minusWeeks(w), base);
		}
		data(group, batch, week, recent);
	}

	void data(long group, long batch, LocalDate week, String normalized) {
		jdbc.update("""
				INSERT INTO search_trend_data (trend_keyword_id, batch_id, week_start, raw_ratio, anchor_ratio, normalized_value)
				VALUES (?, ?, ?, ?, 100, ?)
				""", group, batch, week, new BigDecimal(normalized), new BigDecimal(normalized));
	}

	long batch(LocalDate start, LocalDate end, String status) {
		return jdbc.queryForObject("""
				INSERT INTO trend_collection_batches (period_start, period_end, status, started_at, finished_at)
				VALUES (?, ?, ?, now(), now()) RETURNING id
				""", Long.class, start, end, status);
	}

	long product(String status) {
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "출처-" + UUID.randomUUID());
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"브랜드-" + UUID.randomUUID());
		return jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status, status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories WHERE code = 'SERUM'), ?, ?, 20000, 'COMPLETE', ?, current_date, now(), now())
				RETURNING id
				""", Long.class, brand, source, "트렌드-" + UUID.randomUUID(), status);
	}

	long ingredient() {
		return jdbc.queryForObject(
				"INSERT INTO ingredients (standard_name, created_at, updated_at) VALUES (?, now(), now()) RETURNING id",
				Long.class, "트렌드성분-" + UUID.randomUUID());
	}

	long productGroup(long productId) {
		return jdbc.queryForObject("""
				INSERT INTO trend_keywords (product_id, group_name, keywords, updated_at)
				VALUES (?, ?, ARRAY['상품'], now()) RETURNING id
				""", Long.class, productId, "상품그룹-" + UUID.randomUUID());
	}

	long ingredientGroup(long ingredientId) {
		return jdbc.queryForObject("""
				INSERT INTO trend_keywords (ingredient_id, group_name, keywords, updated_at)
				VALUES (?, ?, ARRAY['성분'], now()) RETURNING id
				""", Long.class, ingredientId, "성분그룹-" + UUID.randomUUID());
	}

	/** 그 주 수요일 정오(Asia/Seoul)에 한 행동 */
	void action(UUID actor, long productId, String type, LocalDate week) {
		jdbc.update("INSERT INTO product_actions (actor_key, product_id, action_type, occurred_at) VALUES (?, ?, ?, ?)", actor,
				productId, type,
				Timestamp.from(week.plusDays(2).atTime(12, 0).atZone(TrendCollectionService.ZONE).toInstant()));
	}

	List<Map<String, Object>> items(long snapshotId, String column) {
		return jdbc.queryForList("SELECT * FROM trend_snapshot_items WHERE snapshot_id = ? ORDER BY rank", snapshotId);
	}
}
