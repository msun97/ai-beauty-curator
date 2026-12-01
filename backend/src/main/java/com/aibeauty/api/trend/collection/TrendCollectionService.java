package com.aibeauty.api.trend.collection;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Array;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.aibeauty.api.trend.collection.DataLabClient.Group;
import com.aibeauty.api.trend.collection.DataLabClient.Point;
import com.aibeauty.api.trend.collection.DataLabClient.Request;

/**
 * 외부 관심도 수집 (FR-TRD-06). 활성 키워드 그룹의 주간 검색량을 받아 원본 그대로 저장한다.
 *
 * <ul>
 * <li>API 값은 요청마다 최댓값이 100인 상대값이라, 모든 요청에 같은 기준 키워드 그룹을 넣고 그 값으로 보정한다
 * (normalized = raw ÷ anchor × 100). 원본(raw)과 기준값(anchor)을 함께 저장해 보정 방식이 바뀌어도 다시 수집하지 않는다.</li>
 * <li>요청 하나가 실패해도 나머지는 계속 받는다. 전부 성공 SUCCESS · 일부 PARTIAL · 전부 실패 FAILED.
 * 이전 배치의 데이터는 지우지 않으므로 실패해도 직전 데이터가 남는다 (NFR-REL-03).</li>
 * <li>API 키가 없으면 배치를 만들지 않고 건너뛴다.</li>
 * </ul>
 */
@Service
public class TrendCollectionService {

	public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
	/** 응답 안에서 기준 키워드 그룹의 이름 (대상 그룹은 trend_keywords.id를 이름으로 쓴다) */
	static final String ANCHOR_NAME = "anchor";
	/** 기준값이 이보다 작으면 보정값이 지나치게 커져 믿기 어려우므로 비워 둔다 */
	static final BigDecimal MIN_ANCHOR_RATIO = new BigDecimal("0.01");
	/** 이보다 오래 RUNNING인 배치는 비정상 종료로 보고 FAILED로 정리한다 */
	static final Duration STALE_RUNNING = Duration.ofHours(6);
	private static final int MAX_ERROR_LENGTH = 2000;

	private static final Logger log = LoggerFactory.getLogger(TrendCollectionService.class);

	public record Outcome(long batchId, String status, int requestCount, int savedRows, String errorMessage) {
	}

	record KeywordGroup(long id, List<String> keywords) {
	}

	private final TrendCollectionProperties properties;
	private final DataLabClient client;
	private final NamedParameterJdbcTemplate jdbc;
	private final TransactionTemplate transaction;
	private final Clock clock;

	public TrendCollectionService(TrendCollectionProperties properties, DataLabClient client,
			NamedParameterJdbcTemplate jdbc, TransactionTemplate transaction, Clock clock) {
		this.properties = properties;
		this.client = client;
		this.jdbc = jdbc;
		this.transaction = transaction;
		this.clock = clock;
	}

	/** 지난 일요일까지 꽉 찬 N주(월~일)를 수집한다. 키가 없거나 이미 수집 중이면 비어 있다 */
	public Optional<Outcome> collect() {
		LocalDate end = LocalDate.now(clock.withZone(ZONE)).with(TemporalAdjusters.previous(DayOfWeek.SUNDAY));
		return collect(end.minusWeeks(properties.weeks()).plusDays(1), end);
	}

	public Optional<Outcome> collect(LocalDate start, LocalDate end) {
		if (!properties.hasCredentials()) {
			log.warn("네이버 데이터랩 API 키(NAVER_CLIENT_ID/NAVER_CLIENT_SECRET)가 없어 외부 관심도 수집을 건너뜁니다");
			return Optional.empty();
		}
		Optional<Long> started = start(start, end);
		if (started.isEmpty()) {
			log.warn("이미 실행 중인 외부 관심도 수집이 있어 건너뜁니다");
			return Optional.empty();
		}
		long batchId = started.get();
		try {
			return Optional.of(run(batchId, start, end));
		} catch (RuntimeException e) {
			log.error("외부 관심도 수집 실패 (batch={})", batchId, e);
			return Optional.of(finish(batchId, "FAILED", 0, 0, List.of(describe(e))));
		}
	}

	private Outcome run(long batchId, LocalDate start, LocalDate end) {
		Optional<KeywordGroup> anchor = groups(true).stream().findFirst();
		if (anchor.isEmpty()) {
			return finish(batchId, "FAILED", 0, 0, List.of("활성 기준 키워드 그룹이 없습니다"));
		}
		List<KeywordGroup> targets = groups(false);
		int requests = 0;
		int succeeded = 0;
		int saved = 0;
		List<String> errors = new ArrayList<>();
		for (int from = 0; from < targets.size(); from += properties.targetsPerRequest()) {
			List<KeywordGroup> chunk = targets.subList(from,
					Math.min(from + properties.targetsPerRequest(), targets.size()));
			List<Group> groups = new ArrayList<>();
			groups.add(new Group(ANCHOR_NAME, anchor.get().keywords()));
			chunk.forEach(g -> groups.add(new Group(String.valueOf(g.id()), g.keywords())));
			requests++;
			try {
				Map<String, List<Point>> points = client.fetch(new Request(start, end, groups));
				saved += save(batchId, chunk, points);
				succeeded++;
			} catch (RuntimeException e) {
				String ids = chunk.stream().map(g -> String.valueOf(g.id())).collect(Collectors.joining(","));
				errors.add("그룹 " + ids + ": " + describe(e));
			}
		}
		String status = errors.isEmpty() ? "SUCCESS" : succeeded == 0 ? "FAILED" : "PARTIAL";
		return finish(batchId, status, requests, saved, errors);
	}

	/** 요청 하나의 결과를 한 트랜잭션으로 저장한다. 응답에 기준 키워드가 없으면 보정할 수 없어 실패로 본다 */
	private int save(long batchId, List<KeywordGroup> chunk, Map<String, List<Point>> points) {
		List<Point> anchorPoints = points.get(ANCHOR_NAME);
		if (anchorPoints == null) {
			throw new IllegalStateException("응답에 기준 키워드 그룹이 없습니다");
		}
		Map<LocalDate, BigDecimal> anchorByWeek = new HashMap<>();
		anchorPoints.forEach(p -> anchorByWeek.put(p.period(), p.ratio()));
		List<SqlParameterSource> rows = new ArrayList<>();
		for (KeywordGroup group : chunk) {
			for (Point point : points.getOrDefault(String.valueOf(group.id()), List.of())) {
				BigDecimal anchorRatio = anchorByWeek.get(point.period());
				rows.add(new MapSqlParameterSource()
					.addValue("keywordId", group.id())
					.addValue("batchId", batchId)
					.addValue("week", point.period())
					.addValue("raw", point.ratio())
					.addValue("anchor", anchorRatio)
					.addValue("normalized", normalize(point.ratio(), anchorRatio)));
			}
		}
		transaction.executeWithoutResult(status -> jdbc.batchUpdate("""
				INSERT INTO search_trend_data (trend_keyword_id, batch_id, week_start, raw_ratio, anchor_ratio, normalized_value)
				VALUES (:keywordId, :batchId, :week, :raw, :anchor, :normalized)
				""", rows.toArray(SqlParameterSource[]::new)));
		return rows.size();
	}

	/** raw ÷ anchor × 100. 기준값이 없거나 너무 작으면 null */
	static BigDecimal normalize(BigDecimal raw, BigDecimal anchor) {
		if (raw == null || anchor == null || anchor.compareTo(MIN_ANCHOR_RATIO) < 0) {
			return null;
		}
		return raw.multiply(BigDecimal.valueOf(100)).divide(anchor, 5, RoundingMode.HALF_UP);
	}

	/**
	 * 활성 키워드 그룹 (ID 순). 제외어에 적은 검색어는 요청에서 빼고(데이터랩은 "빼고 세기"를 지원하지 않음),
	 * 그룹당 정해진 수까지만 보낸다. 보낼 검색어가 남지 않은 그룹은 건너뛴다.
	 */
	List<KeywordGroup> groups(boolean anchor) {
		return jdbc.query("""
				SELECT id, keywords, exclude_keywords FROM trend_keywords
				WHERE is_active AND is_anchor = :anchor ORDER BY id
				""", new MapSqlParameterSource("anchor", anchor), (rs, n) -> {
			Set<String> excluded = Arrays.stream(strings(rs.getArray("exclude_keywords")))
				.map(TrendCollectionService::key)
				.collect(Collectors.toSet());
			List<String> keywords = new LinkedHashSet<>(Arrays.stream(strings(rs.getArray("keywords")))
				.map(String::strip)
				.filter(k -> !k.isEmpty() && !excluded.contains(key(k)))
				.toList()).stream().limit(properties.keywordsPerGroup()).toList();
			return new KeywordGroup(rs.getLong("id"), keywords);
		}).stream().filter(g -> {
			if (g.keywords().isEmpty()) {
				log.warn("보낼 검색어가 없어 트렌드 키워드 그룹 {}을(를) 건너뜁니다", g.id());
				return false;
			}
			return true;
		}).toList();
	}

	private Optional<Long> start(LocalDate start, LocalDate end) {
		Instant now = clock.instant();
		jdbc.update("""
				UPDATE trend_collection_batches
				SET status = 'FAILED', error_message = '비정상 종료로 끝나지 않은 배치', finished_at = :now
				WHERE status = 'RUNNING' AND started_at < :staleBefore
				""", new MapSqlParameterSource("now", Timestamp.from(now))
			.addValue("staleBefore", Timestamp.from(now.minus(STALE_RUNNING))));
		try {
			return Optional.ofNullable(jdbc.queryForObject("""
					INSERT INTO trend_collection_batches (period_start, period_end, status, started_at)
					VALUES (:start, :end, 'RUNNING', :now) RETURNING id
					""", new MapSqlParameterSource("start", start).addValue("end", end)
				.addValue("now", Timestamp.from(now)), Long.class));
		} catch (DuplicateKeyException e) {
			return Optional.empty();
		}
	}

	private Outcome finish(long batchId, String status, int requests, int saved, List<String> errors) {
		String message = errors.isEmpty() ? null : String.join("\n", errors);
		if (message != null && message.length() > MAX_ERROR_LENGTH) {
			message = message.substring(0, MAX_ERROR_LENGTH) + "…";
		}
		jdbc.update("""
				UPDATE trend_collection_batches
				SET status = :status, request_count = :requests, error_message = :message, finished_at = :now
				WHERE id = :id
				""", new MapSqlParameterSource("status", status).addValue("requests", requests)
			.addValue("message", message)
			.addValue("now", Timestamp.from(clock.instant()))
			.addValue("id", batchId));
		if ("SUCCESS".equals(status)) {
			log.info("외부 관심도 수집 완료 (batch={}, 요청 {}회, {}행 저장)", batchId, requests, saved);
		} else {
			log.warn("외부 관심도 수집 {} (batch={}, 요청 {}회, {}행 저장): {}", status, batchId, requests, saved, message);
		}
		return new Outcome(batchId, status, requests, saved, message);
	}

	private static String describe(RuntimeException e) {
		return e instanceof DataLabClient.DataLabException ? e.getMessage()
				: e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
	}

	private static String key(String keyword) {
		return keyword.strip().toLowerCase(Locale.ROOT);
	}

	private static String[] strings(Array array) throws SQLException {
		return array == null ? new String[0] : (String[]) array.getArray();
	}
}
