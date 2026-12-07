package com.aibeauty.api.trend.query;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.trend.snapshot.TrendSnapshotService;

/**
 * 트렌드 조회 API (FR-TRD-01·02·04, NFR-REL-03). 모두 비로그인 상태로 호출한다.
 * "가장 최근 스냅샷"이 다른 테스트 데이터와 섞이지 않도록 테스트마다 스냅샷을 비우고, 트랜잭션을 롤백한다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TrendApiIntegrationTest {

	static final String WEIGHTS = """
			{"search": 70, "service": 30, "baseWeeks": 4, "growthCap": 200, "minSearchBase": 1, "minServiceBase": 5,
			 "actionWeight": "모든 행동 1건", "maxItems": 100}""";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	LocalDate lastWeek;
	long brandId;
	long sourceId;

	@BeforeEach
	void setUp() {
		jdbc.update("DELETE FROM trend_snapshots");
		lastWeek = TrendSnapshotService.lastWeekStart(Clock.systemUTC());
		sourceId = jdbc.queryForObject("""
				INSERT INTO data_sources (name, source_type, url) VALUES ('브랜드 공식몰', 'MANUAL', 'https://brand.example.com')
				RETURNING id""", Long.class);
		brandId = jdbc.queryForObject("INSERT INTO brands (name) VALUES ('트렌드브랜드') RETURNING id", Long.class);
	}

	@Test
	@DisplayName("스냅샷이 아직 없으면 오류 없이 basis가 null인 빈 목록을 준다")
	void noSnapshot() throws Exception {
		mockMvc.perform(get("/api/trends/products"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.basis").doesNotExist())
			.andExpect(jsonPath("$.items", hasSize(0)))
			.andExpect(jsonPath("$.hasNext").value(false));
		mockMvc.perform(get("/api/trends/ingredients"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", hasSize(0)));
	}

	@Test
	@DisplayName("가장 최근 스냅샷의 순위와 근거를 순위 순으로 주고, 숨긴 상품은 빼되 순위 번호는 그대로 둔다")
	void latestProductRanking() throws Exception {
		long a = product("장벽 토너", "ACTIVE");
		long hidden = product("숨긴 세럼", "HIDDEN");
		long b = product("모이스트 크림", "ACTIVE");
		long old = snapshot("PRODUCT", lastWeek.minusWeeks(1));
		item(old, "product_id", a, 1, "10", null, null, "NEW");
		long latest = snapshot("PRODUCT", lastWeek);
		item(latest, "product_id", b, 3, "12.5", null, null, "NEW");
		item(latest, "product_id", a, 1, "48", "100", 1, "SAME");
		item(latest, "product_id", hidden, 2, "90", null, null, "NEW");

		mockMvc.perform(get("/api/trends/products"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.basis.snapshotId").value(latest))
			.andExpect(jsonPath("$.basis.periodStart").value(lastWeek.toString()))
			.andExpect(jsonPath("$.basis.periodEnd").value(lastWeek.plusDays(6).toString()))
			.andExpect(jsonPath("$.basis.methodVersion").value("1.0"))
			.andExpect(jsonPath("$.basis.delayed").value(false))
			.andExpect(jsonPath("$.items[*].product.name").value(contains("장벽 토너", "모이스트 크림")))
			.andExpect(jsonPath("$.items[*].rank.rank").value(contains(1, 3)))
			.andExpect(jsonPath("$.items[0].rank.rankChange").value("SAME"))
			.andExpect(jsonPath("$.items[0].rank.previousRank").value(1))
			.andExpect(jsonPath("$.items[0].rank.searchGrowthRate").value(48))
			.andExpect(jsonPath("$.items[0].rank.serviceGrowthRate").value(100))
			.andExpect(jsonPath("$.items[0].product.brandName").value("트렌드브랜드"))
			.andExpect(jsonPath("$.items[1].rank.serviceGrowthRate").doesNotExist())
			.andExpect(jsonPath("$.items[1].rank.previousRank").doesNotExist());
	}

	@Test
	@DisplayName("최근 스냅샷이 지난주 것이 아니면 delayed=true로 직전 스냅샷을 준다")
	void delayed() throws Exception {
		long product = product("지난 토너", "ACTIVE");
		long older = snapshot("PRODUCT", lastWeek.minusWeeks(1));
		item(older, "product_id", product, 1, "20", null, null, "NEW");

		mockMvc.perform(get("/api/trends/products"))
			.andExpect(jsonPath("$.basis.delayed").value(true))
			.andExpect(jsonPath("$.basis.periodStart").value(lastWeek.minusWeeks(1).toString()))
			.andExpect(jsonPath("$.items", hasSize(1)));
	}

	@Test
	@DisplayName("snapshotId를 넘기면 그사이 새 스냅샷이 생겨도 같은 스냅샷의 다음 페이지를 준다")
	void pagesStayOnSnapshot() throws Exception {
		long first = snapshot("PRODUCT", lastWeek.minusWeeks(1));
		for (int rank = 1; rank <= 3; rank++) {
			item(first, "product_id", product("토너 " + rank, "ACTIVE"), rank, "10", null, null, "NEW");
		}
		mockMvc.perform(get("/api/trends/products").param("size", "2"))
			.andExpect(jsonPath("$.items[*].product.name").value(contains("토너 1", "토너 2")))
			.andExpect(jsonPath("$.hasNext").value(true));

		long newer = snapshot("PRODUCT", lastWeek);
		item(newer, "product_id", product("새 토너", "ACTIVE"), 1, "10", null, null, "NEW");

		mockMvc.perform(get("/api/trends/products").param("size", "2").param("page", "1")
				.param("snapshotId", String.valueOf(first)))
			.andExpect(jsonPath("$.basis.snapshotId").value(first))
			.andExpect(jsonPath("$.items[*].product.name").value(contains("토너 3")))
			.andExpect(jsonPath("$.hasNext").value(false));
	}

	@Test
	@DisplayName("없거나 다른 대상(성분)의 snapshotId면 404")
	void unknownSnapshot() throws Exception {
		long ingredientSnapshot = snapshot("INGREDIENT", lastWeek);

		mockMvc.perform(get("/api/trends/products").param("snapshotId", String.valueOf(ingredientSnapshot)))
			.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/trends/products").param("snapshotId", "999999999"))
			.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("성분 순위는 성분명, 일반적 특성, 노출 중인 포함 상품 수를 함께 준다")
	void ingredientRanking() throws Exception {
		long ceramide = ingredient("세라마이드엔피", "보습에 많이 쓰이는 성분이다.");
		long panthenol = ingredient("판테놀", null);
		line(product("크림 1", "ACTIVE"), ceramide);
		line(product("크림 2", "ACTIVE"), ceramide);
		line(product("숨긴 크림", "HIDDEN"), ceramide);
		long snapshot = snapshot("INGREDIENT", lastWeek);
		item(snapshot, "ingredient_id", panthenol, 2, "21", null, 3, "UP");
		item(snapshot, "ingredient_id", ceramide, 1, "32", null, null, "NEW");

		mockMvc.perform(get("/api/trends/ingredients"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.basis.snapshotId").value(snapshot))
			.andExpect(jsonPath("$.items[*].ingredient.standardName").value(contains("세라마이드엔피", "판테놀")))
			.andExpect(jsonPath("$.items[0].ingredient.id").value(ceramide))
			.andExpect(jsonPath("$.items[0].ingredient.description").value("보습에 많이 쓰이는 성분이다."))
			.andExpect(jsonPath("$.items[0].ingredient.productCount").value(2))
			.andExpect(jsonPath("$.items[0].rank.searchGrowthRate").value(32))
			.andExpect(jsonPath("$.items[1].ingredient.description").doesNotExist())
			.andExpect(jsonPath("$.items[1].ingredient.productCount").value(0))
			.andExpect(jsonPath("$.items[1].rank.rankChange").value("UP"))
			.andExpect(jsonPath("$.items[1].rank.previousRank").value(3));
	}

	@Test
	@DisplayName("산정 기준은 최근 상품 스냅샷에 저장된 값을 주고, 스냅샷이 없으면 현재 산정 방식 값을 준다")
	void criteria() throws Exception {
		mockMvc.perform(get("/api/trends/criteria"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.methodVersion").value("1.0"))
			.andExpect(jsonPath("$.searchWeight").value(70))
			.andExpect(jsonPath("$.serviceWeight").value(30))
			.andExpect(jsonPath("$.baseWeeks").value(4))
			.andExpect(jsonPath("$.growthCap").value(200))
			.andExpect(jsonPath("$.minServiceBase").value(5))
			.andExpect(jsonPath("$.maxItems").value(100));

		jdbc.update("""
				INSERT INTO trend_snapshots (target_type, period_start, period_end, method_version, weights, created_at)
				VALUES ('PRODUCT', ?, ?, '0.9', CAST(? AS jsonb), now())""", lastWeek, lastWeek.plusDays(6),
				WEIGHTS.replace("\"search\": 70", "\"search\": 80").replace("\"service\": 30", "\"service\": 20"));

		mockMvc.perform(get("/api/trends/criteria"))
			.andExpect(jsonPath("$.methodVersion").value("0.9"))
			.andExpect(jsonPath("$.searchWeight").value(80))
			.andExpect(jsonPath("$.serviceWeight").value(20))
			.andExpect(jsonPath("$.minSearchBase").value(1));
	}

	private long snapshot(String target, LocalDate weekStart) {
		return jdbc.queryForObject("""
				INSERT INTO trend_snapshots (target_type, period_start, period_end, method_version, weights, created_at)
				VALUES (?, ?, ?, '1.0', CAST(? AS jsonb), now()) RETURNING id
				""", Long.class, target, weekStart, weekStart.plusDays(6), WEIGHTS);
	}

	private void item(long snapshotId, String column, long targetId, int rank, String search, String service,
			Integer previousRank, String change) {
		jdbc.update("INSERT INTO trend_snapshot_items (snapshot_id, " + column
				+ ", rank, total_score, search_growth_rate, service_growth_rate, previous_rank, rank_change) "
				+ "VALUES (?, ?, ?, 50, CAST(? AS numeric), CAST(? AS numeric), ?, ?)",
				snapshotId, targetId, rank, search, service, previousRank, change);
	}

	private long product(String name, String status) {
		return jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, status, ingredient_status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories WHERE code = 'TONER'), ?, ?, 10000, ?, 'COMPLETE', current_date, now(), now())
				RETURNING id
				""", Long.class, brandId, sourceId, name, status);
	}

	private long ingredient(String name, String description) {
		return jdbc.queryForObject("""
				INSERT INTO ingredients (standard_name, description, source_name, created_at, updated_at)
				VALUES (?, ?, '식약처 화장품 원료성분정보', now(), now()) RETURNING id
				""", Long.class, name, description);
	}

	private void line(long productId, long ingredientId) {
		jdbc.update("INSERT INTO product_ingredients VALUES (?, 1, ?, ?)", productId, ingredientId, "원료");
	}
}
