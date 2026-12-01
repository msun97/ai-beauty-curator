package com.aibeauty.api.trend.collection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.doAnswer;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.trend.collection.DataLabClient.DataLabException;
import com.aibeauty.api.trend.collection.DataLabClient.Group;
import com.aibeauty.api.trend.collection.DataLabClient.Point;
import com.aibeauty.api.trend.collection.DataLabClient.Request;
import com.aibeauty.api.trend.collection.TrendCollectionService.Outcome;

/**
 * 외부 관심도 수집 (FR-TRD-06, NFR-REL-03). 실제 데이터랩 대신 가짜 클라이언트로 응답을 정한다.
 * 테스트마다 기존 대상 그룹을 꺼서, 이 테스트가 만든 그룹만 수집되게 한다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = { "app.trend.collection.client-id=test-id", "app.trend.collection.client-secret=test-secret" })
@ActiveProfiles("test")
class TrendCollectionIntegrationTest {

	static final LocalDate START = LocalDate.of(2026, 10, 5);
	static final LocalDate END = LocalDate.of(2026, 11, 29);
	static final LocalDate WEEK1 = START;
	static final LocalDate WEEK2 = START.plusWeeks(1);

	@Autowired
	TrendCollectionService service;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	DataLabClient client;

	final List<Request> requests = new ArrayList<>();

	@BeforeEach
	void setUp() {
		jdbc.update("UPDATE trend_keywords SET is_active = false WHERE NOT is_anchor");
		jdbc.update("UPDATE trend_collection_batches SET status = 'FAILED' WHERE status = 'RUNNING'");
	}

	@Test
	@DisplayName("4개씩 나눠 모든 요청에 기준 키워드를 넣고, 원본·기준값·보정값을 저장한다 (기준값이 너무 작으면 보정값은 비움)")
	void collectsAndNormalizes() {
		List<Long> groups = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			groups.add(group(List.of("성분" + i), List.of()));
		}
		answer(request -> respond(request, Map.of(WEEK1, "50", WEEK2, "0.005"), Map.of(WEEK1, "25", WEEK2, "10")));

		Outcome outcome = service.collect(START, END).orElseThrow();

		assertThat(outcome.status()).isEqualTo("SUCCESS");
		assertThat(outcome.requestCount()).isEqualTo(2);
		assertThat(outcome.savedRows()).isEqualTo(10);
		assertThat(requests).hasSize(2).allSatisfy(r -> {
			assertThat(r.groups().get(0)).isEqualTo(new Group(TrendCollectionService.ANCHOR_NAME, List.of("화장품")));
			assertThat(r.groups()).hasSizeLessThanOrEqualTo(5);
			assertThat(r.startDate()).isEqualTo(START);
			assertThat(r.endDate()).isEqualTo(END);
		});
		assertThat(requests.stream().flatMap(r -> r.groups().stream().skip(1)).map(Group::name).toList())
			.containsExactlyElementsOf(groups.stream().map(String::valueOf).toList());

		Map<String, Object> week1 = row(outcome.batchId(), groups.get(0), WEEK1);
		assertThat((BigDecimal) week1.get("raw_ratio")).isEqualByComparingTo("25");
		assertThat((BigDecimal) week1.get("anchor_ratio")).isEqualByComparingTo("50");
		assertThat((BigDecimal) week1.get("normalized_value")).isEqualByComparingTo("50");
		Map<String, Object> week2 = row(outcome.batchId(), groups.get(4), WEEK2);
		assertThat((BigDecimal) week2.get("anchor_ratio")).isEqualByComparingTo("0.005");
		assertThat(week2.get("normalized_value")).isNull();

		Map<String, Object> batch = jdbc.queryForMap("SELECT * FROM trend_collection_batches WHERE id = ?", outcome.batchId());
		assertThat(batch.get("status")).isEqualTo("SUCCESS");
		assertThat(batch.get("request_count")).isEqualTo(2);
		assertThat(batch.get("finished_at")).isNotNull();
	}

	@Test
	@DisplayName("기간을 정하지 않으면 지난 일요일까지 꽉 찬 8주(월~일)를 수집한다")
	void defaultPeriodIsLastEightFullWeeks() {
		group(List.of("레티놀"), List.of());
		answer(request -> respond(request, Map.of(), Map.of()));

		service.collect().orElseThrow();

		Request request = requests.get(0);
		LocalDate today = LocalDate.now(Clock.system(TrendCollectionService.ZONE));
		assertThat(request.endDate().getDayOfWeek()).isEqualTo(DayOfWeek.SUNDAY);
		assertThat(request.endDate()).isBefore(today).isAfterOrEqualTo(today.minusDays(7));
		assertThat(request.startDate().getDayOfWeek()).isEqualTo(DayOfWeek.MONDAY);
		assertThat(request.startDate()).isEqualTo(request.endDate().minusWeeks(8).plusDays(1));
	}

	@Test
	@DisplayName("제외어는 요청에서 빼고 그룹당 5개까지 보낸다. 보낼 검색어가 없는 그룹은 건너뛴다")
	void excludesAndLimitsKeywords() {
		long retinol = group(List.of("레티놀", "retinol", " 레티놀 ", "레티놀 크림", "A", "B", "C", "D"), List.of("RETINOL"));
		long empty = group(List.of("향료"), List.of("향료"));
		answer(request -> respond(request, Map.of(), Map.of()));

		service.collect(START, END).orElseThrow();

		assertThat(requests).hasSize(1);
		assertThat(requests.get(0).groups()).extracting(Group::name).containsExactly("anchor", String.valueOf(retinol))
			.doesNotContain(String.valueOf(empty));
		assertThat(requests.get(0).groups().get(1).keywords()).containsExactly("레티놀", "레티놀 크림", "A", "B", "C");
	}

	@Test
	@DisplayName("요청 하나가 실패해도 나머지는 저장하고 PARTIAL로 기록한다")
	void partialFailure() {
		List<Long> groups = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			groups.add(group(List.of("부분" + i), List.of()));
		}
		String failing = String.valueOf(groups.get(4));
		answer(request -> {
			if (request.groups().stream().anyMatch(g -> g.name().equals(failing))) {
				throw new DataLabException("HTTP 500 ", true);
			}
			return respond(request, Map.of(WEEK1, "50"), Map.of(WEEK1, "25"));
		});

		Outcome outcome = service.collect(START, END).orElseThrow();

		assertThat(outcome.status()).isEqualTo("PARTIAL");
		assertThat(outcome.requestCount()).isEqualTo(2);
		assertThat(outcome.savedRows()).isEqualTo(4);
		assertThat(outcome.errorMessage()).isEqualTo("그룹 " + failing + ": HTTP 500 ");
		assertThat(jdbc.queryForObject("SELECT error_message FROM trend_collection_batches WHERE id = ?", String.class,
				outcome.batchId())).isEqualTo(outcome.errorMessage());
	}

	@Test
	@DisplayName("모두 실패하면 FAILED로 기록하고 이전 배치의 데이터는 그대로 남는다")
	void failureKeepsPreviousData() {
		long id = group(List.of("나이아신아마이드"), List.of());
		answer(request -> respond(request, Map.of(WEEK1, "50"), Map.of(WEEK1, "25")));
		Outcome previous = service.collect(START, END).orElseThrow();

		requests.clear();
		answer(request -> {
			throw new DataLabException("HTTP 401 인증 실패", false);
		});
		Outcome failed = service.collect(START, END).orElseThrow();

		assertThat(failed.status()).isEqualTo("FAILED");
		assertThat(failed.savedRows()).isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM search_trend_data WHERE batch_id = ? AND trend_keyword_id = ?",
				Long.class, previous.batchId(), id)).isEqualTo(1);
	}

	@Test
	@DisplayName("응답에 기준 키워드가 없으면 보정할 수 없어 그 요청은 실패로 본다")
	void missingAnchorInResponse() {
		long id = group(List.of("세라마이드"), List.of());
		answer(request -> Map.of(String.valueOf(id), List.of(new Point(WEEK1, new BigDecimal("25")))));

		Outcome outcome = service.collect(START, END).orElseThrow();

		assertThat(outcome.status()).isEqualTo("FAILED");
		assertThat(outcome.errorMessage()).contains("기준 키워드");
	}

	@Test
	@DisplayName("활성 기준 키워드 그룹이 없으면 API를 부르지 않고 FAILED")
	void noActiveAnchor() {
		group(List.of("병풀"), List.of());
		jdbc.update("UPDATE trend_keywords SET is_active = false WHERE is_anchor AND group_name = '기준: 화장품'");
		List<Long> otherAnchors = jdbc.queryForList(
				"UPDATE trend_keywords SET is_active = false WHERE is_anchor AND is_active RETURNING id", Long.class);
		try {
			Outcome outcome = service.collect(START, END).orElseThrow();
			assertThat(outcome.status()).isEqualTo("FAILED");
			assertThat(outcome.errorMessage()).isEqualTo("활성 기준 키워드 그룹이 없습니다");
			verify(client, never()).fetch(any());
		} finally {
			jdbc.update("UPDATE trend_keywords SET is_active = true WHERE group_name = '기준: 화장품'");
			otherAnchors.forEach(a -> jdbc.update("UPDATE trend_keywords SET is_active = true WHERE id = ?", a));
		}
	}

	@Test
	@DisplayName("이미 수집 중이면 건너뛰고, 6시간 넘게 RUNNING인 배치는 FAILED로 정리한 뒤 수집한다")
	void oneRunningBatchAtATime() {
		group(List.of("판테놀"), List.of());
		answer(request -> respond(request, Map.of(), Map.of()));
		long running = runningBatch(Duration.ofMinutes(10));

		assertThat(service.collect(START, END)).isEmpty();
		verifyNoInteractions(client);

		jdbc.update("UPDATE trend_collection_batches SET started_at = now() - interval '7 hours' WHERE id = ?", running);
		assertThat(service.collect(START, END)).hasValueSatisfying(o -> assertThat(o.status()).isEqualTo("SUCCESS"));
		assertThat(jdbc.queryForObject("SELECT status FROM trend_collection_batches WHERE id = ?", String.class, running))
			.isEqualTo("FAILED");
	}

	@Test
	@DisplayName("API 키가 없으면 배치를 만들지 않고 건너뛴다")
	void skipsWithoutCredentials() {
		DataLabClient untouched = org.mockito.Mockito.mock(DataLabClient.class);
		TrendCollectionProperties noKeys = new TrendCollectionProperties("", "", null, 8, 5, 5, 3, Duration.ZERO);
		TrendCollectionService withoutKeys = new TrendCollectionService(noKeys, untouched, null, null, Clock.systemUTC());

		assertThat(withoutKeys.collect()).isEmpty();
		verifyNoInteractions(untouched);
	}

	@Test
	@DisplayName("보정값은 원본 ÷ 기준 × 100 (소수 5자리), 기준값이 없거나 0.01 미만이면 비운다")
	void normalize() {
		assertThat(TrendCollectionService.normalize(new BigDecimal("25"), new BigDecimal("50"))).isEqualByComparingTo("50");
		assertThat(TrendCollectionService.normalize(new BigDecimal("1"), new BigDecimal("3"))).isEqualTo(new BigDecimal("33.33333"));
		assertThat(TrendCollectionService.normalize(new BigDecimal("25"), new BigDecimal("0.01"))).isEqualByComparingTo("250000");
		assertThat(TrendCollectionService.normalize(new BigDecimal("25"), new BigDecimal("0.009"))).isNull();
		assertThat(TrendCollectionService.normalize(new BigDecimal("25"), null)).isNull();
	}

	// --- 도움 함수 ---------------------------------------------------------------

	void answer(Function<Request, Map<String, List<Point>>> responder) {
		// when(...)으로 다시 정하면 이전 응답이 null 인자로 한 번 실행되므로 doAnswer를 쓴다
		doAnswer(invocation -> {
			Request request = invocation.getArgument(0);
			requests.add(request);
			return responder.apply(request);
		}).when(client).fetch(any());
	}

	/** 기준 그룹은 anchor 값, 대상 그룹은 모두 target 값으로 응답한다 */
	static Map<String, List<Point>> respond(Request request, Map<LocalDate, String> anchor, Map<LocalDate, String> target) {
		Map<String, List<Point>> points = new LinkedHashMap<>();
		for (Group group : request.groups()) {
			Map<LocalDate, String> values = group.name().equals(TrendCollectionService.ANCHOR_NAME) ? anchor : target;
			points.put(group.name(), values.entrySet().stream()
				.sorted(Map.Entry.comparingByKey())
				.map(e -> new Point(e.getKey(), new BigDecimal(e.getValue())))
				.toList());
		}
		return points;
	}

	long group(List<String> keywords, List<String> exclude) {
		long ingredient = jdbc.queryForObject(
				"INSERT INTO ingredients (standard_name, created_at, updated_at) VALUES (?, now(), now()) RETURNING id",
				Long.class, "트렌드-" + UUID.randomUUID());
		return jdbc.queryForObject("""
				INSERT INTO trend_keywords (ingredient_id, group_name, keywords, exclude_keywords, updated_at)
				VALUES (?, ?, ?::text[], ?::text[], now()) RETURNING id
				""", Long.class, ingredient, "그룹-" + UUID.randomUUID(), array(keywords), array(exclude));
	}

	static String array(List<String> values) {
		return "{" + String.join(",", values.stream().map(v -> "\"" + v + "\"").toList()) + "}";
	}

	Map<String, Object> row(long batchId, long keywordId, LocalDate week) {
		return jdbc.queryForMap("SELECT * FROM search_trend_data WHERE batch_id = ? AND trend_keyword_id = ? AND week_start = ?",
				batchId, keywordId, week);
	}

	long runningBatch(Duration age) {
		return jdbc.queryForObject("""
				INSERT INTO trend_collection_batches (period_start, period_end, status, started_at)
				VALUES (?, ?, 'RUNNING', now() - make_interval(secs => ?)) RETURNING id
				""", Long.class, START, END, age.toSeconds());
	}
}
