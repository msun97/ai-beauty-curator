package com.aibeauty.api.review.application;

import java.sql.Date;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.review.importer.ReviewFileParser;
import com.aibeauty.api.review.importer.ReviewFileParser.LineError;
import com.aibeauty.api.review.importer.ReviewFileParser.Row;

/**
 * 리뷰 파일 일괄 등록 (FR-ADM-05, NFR-LEG-02).
 *
 * - 형식(ReviewFileParser)과 상품(브랜드+상품명, 상품 등록 파일과 같은 규칙)을 모두 확인한 뒤,
 *   한 행이라도 틀리면 아무것도 저장하지 않고 행별 오류를 돌려준다.
 * - 이미 등록된 리뷰(같은 출처의 같은 external_id)는 건너뛴다. 같은 파일을 다시 올려도 겹치지 않는다.
 * - 출처는 이름으로 찾고, 없으면 새로 만든다. 새 출처는 이용 조건이 필수이고, 기존 출처는 입력한 값만 바꾼다.
 * - dryRun이면 같은 검사를 하고 결과만 돌려준다 (아무것도 저장하지 않음).
 * 등록한 리뷰는 분석 대기(PENDING) 상태가 되고, AI 분석은 별도 스레드에서 한다 (NFR-PERF-04). 새 리뷰가 있으면 커밋 뒤에 분석 실행을 요청한다.
 */
@Service
public class ReviewImportService {

	/** 응답에 담는 오류 최대 개수 (나머지는 개수만 알린다) */
	static final int MAX_REPORTED_ERRORS = 100;

	private final NamedParameterJdbcTemplate jdbc;
	private final Clock clock;
	private final ApplicationEventPublisher events;

	public ReviewImportService(NamedParameterJdbcTemplate jdbc, Clock clock, ApplicationEventPublisher events) {
		this.jdbc = jdbc;
		this.clock = clock;
		this.events = events;
	}

	/**
	 * @param sourceName 출처 이름 (예: 브랜드 공식몰 리뷰)
	 * @param url 출처 주소 (선택)
	 * @param usageTerms 이용 조건 (새 출처면 필수)
	 * @param collectedAt 수집일 (선택)
	 */
	public record Source(String sourceName, String url, String usageTerms, LocalDate collectedAt) {
	}

	/**
	 * @param saved 저장했는지 (오류가 있거나 dryRun이면 false)
	 * @param newReviews 새로 등록한(dryRun이면 등록될) 리뷰 수
	 * @param duplicates 이미 등록돼 있어 건너뛴 리뷰 수
	 * @param errorCount 전체 오류 수 (errors에는 앞에서부터 최대 100개)
	 */
	public record Report(boolean saved, boolean dryRun, int totalRows, int newReviews, int duplicates, Long sourceId,
			int errorCount, List<LineError> errors) {
	}

	@Transactional
	public Report importFile(String text, Source source, boolean dryRun) {
		LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneId.of("Asia/Seoul"));
		ReviewFileParser.Result parsed = ReviewFileParser.parse(text, today);
		List<LineError> errors = new ArrayList<>(parsed.errors());

		Optional<Long> existingSource = findSource(source.sourceName());
		if (existingSource.isEmpty() && isBlank(source.usageTerms())) {
			errors.add(new LineError(0, "usageTerms", "새 출처는 이용 조건을 적어 주세요."));
		}
		Map<ProductKey, Long> products = findProducts(parsed.rows());
		for (Row row : parsed.rows()) {
			if (!products.containsKey(ProductKey.of(row))) {
				errors.add(new LineError(row.lineNo(), "product",
						"등록되지 않은 상품이에요: " + row.brand() + " / " + row.product()));
			}
		}
		// 리뷰 행 수: 형식이 맞은 행 + 형식 오류가 난 행 (파일 전체 오류는 줄 번호 0)
		int totalRows = parsed.rows().size()
				+ (int) parsed.errors().stream().filter(e -> e.lineNo() > 0).map(LineError::lineNo).distinct().count();
		if (!errors.isEmpty()) {
			errors.sort((a, b) -> Integer.compare(a.lineNo(), b.lineNo()));
			return new Report(false, dryRun, totalRows, 0, 0, existingSource.orElse(null), errors.size(),
					List.copyOf(errors.subList(0, Math.min(errors.size(), MAX_REPORTED_ERRORS))));
		}

		Set<String> registered = existingSource.map(this::registeredExternalIds).orElse(Set.of());
		List<Row> newRows = parsed.rows().stream().filter(r -> !registered.contains(r.externalId())).toList();
		int duplicates = parsed.rows().size() - newRows.size();
		if (dryRun) {
			return new Report(false, true, totalRows, newRows.size(), duplicates, existingSource.orElse(null), 0, List.of());
		}

		long sourceId = existingSource.map(id -> updateSource(id, source)).orElseGet(() -> insertSource(source));
		int inserted = insertReviews(sourceId, newRows, products);
		if (inserted > 0) {
			events.publishEvent(new ReviewsImportedEvent(sourceId, inserted));
		}
		// 검사와 저장 사이에 같은 리뷰가 먼저 등록됐으면 ON CONFLICT로 건너뛴 만큼 중복으로 센다
		return new Report(true, false, totalRows, inserted, duplicates + (newRows.size() - inserted), sourceId, 0,
				List.of());
	}

	private Optional<Long> findSource(String name) {
		return jdbc.queryForList("SELECT id FROM data_sources WHERE name = :name", Map.of("name", name), Long.class)
			.stream()
			.findFirst();
	}

	private long insertSource(Source source) {
		return jdbc.queryForObject("""
				INSERT INTO data_sources (name, source_type, url, usage_terms, collected_at)
				VALUES (:name, 'FILE', :url, :terms, :collectedAt)
				RETURNING id
				""", sourceParams(source), Long.class);
	}

	/** 입력한 값만 바꾸고, 비운 항목은 기존 값을 유지한다 */
	private long updateSource(long id, Source source) {
		jdbc.update("""
				UPDATE data_sources
				SET url = COALESCE(:url, url), usage_terms = COALESCE(:terms, usage_terms),
				    collected_at = COALESCE(:collectedAt, collected_at)
				WHERE id = :id
				""", sourceParams(source).addValue("id", id));
		return id;
	}

	private static MapSqlParameterSource sourceParams(Source source) {
		return new MapSqlParameterSource().addValue("name", source.sourceName())
			.addValue("url", blankToNull(source.url()), Types.VARCHAR)
			.addValue("terms", blankToNull(source.usageTerms()), Types.VARCHAR)
			.addValue("collectedAt", source.collectedAt() == null ? null : Date.valueOf(source.collectedAt()), Types.DATE);
	}

	private Set<String> registeredExternalIds(long sourceId) {
		return new HashSet<>(jdbc.queryForList("SELECT external_id FROM reviews WHERE data_source_id = :sourceId",
				Map.of("sourceId", sourceId), String.class));
	}

	private Map<ProductKey, Long> findProducts(List<Row> rows) {
		Map<ProductKey, Long> found = new HashMap<>();
		Set<String> names = new HashSet<>();
		rows.forEach(r -> names.add(r.product()));
		if (names.isEmpty()) {
			return found;
		}
		jdbc.query("""
				SELECT p.id, b.name AS brand, p.name
				FROM products p JOIN brands b ON b.id = p.brand_id
				WHERE p.name IN (:names)
				""", Map.of("names", names),
				rs -> {
					found.put(new ProductKey(rs.getString("brand"), rs.getString("name")), rs.getLong("id"));
				});
		return found;
	}

	private int insertReviews(long sourceId, List<Row> rows, Map<ProductKey, Long> products) {
		if (rows.isEmpty()) {
			return 0;
		}
		Timestamp now = Timestamp.from(Instant.now(clock));
		MapSqlParameterSource[] batch = rows.stream()
			.map(r -> new MapSqlParameterSource().addValue("productId", products.get(ProductKey.of(r)))
				.addValue("sourceId", sourceId)
				.addValue("externalId", r.externalId())
				.addValue("content", r.content())
				.addValue("rating", r.rating(), Types.SMALLINT)
				.addValue("skinType", r.skinType() == null ? null : r.skinType().name(), Types.VARCHAR)
				.addValue("writtenAt", r.writtenAt() == null ? null : Date.valueOf(r.writtenAt()), Types.DATE)
				.addValue("now", now))
			.toArray(MapSqlParameterSource[]::new);
		int[] counts = jdbc.batchUpdate("""
				INSERT INTO reviews (product_id, data_source_id, external_id, content, rating, reviewer_skin_type,
				                     written_at, analysis_status, created_at)
				VALUES (:productId, :sourceId, :externalId, :content, :rating, :skinType, :writtenAt, 'PENDING', :now)
				ON CONFLICT (data_source_id, external_id) DO NOTHING
				""", batch);
		int inserted = 0;
		for (int count : counts) {
			inserted += Math.max(count, 0);
		}
		return inserted;
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	private static String blankToNull(String value) {
		return isBlank(value) ? null : value.strip();
	}

	/** 브랜드+상품명 (앞뒤 공백 제외, 대소문자 구분) */
	record ProductKey(String brand, String name) {

		static ProductKey of(Row row) {
			return new ProductKey(row.brand(), row.product());
		}
	}
}
