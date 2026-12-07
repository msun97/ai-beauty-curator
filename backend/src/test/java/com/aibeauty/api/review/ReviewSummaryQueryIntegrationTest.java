package com.aibeauty.api.review;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.global.ai.LlmClient;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.review.analysis.ReviewPrompt;

/**
 * 리뷰 세 줄 요약 조회 (FR-REV-03, 04, 05). 요약·분석 결과는 DB에 바로 넣는다.
 * 본문과 요약 문장은 형식 확인용 문자열이며 실제 리뷰나 AI 응답이 아니다. 모든 요청은 비회원으로 보낸다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReviewSummaryQueryIntegrationTest {

	private static final String ANALYSIS_VERSION = ReviewPrompt.ANALYSIS.version();

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	LlmClient client;

	@MockitoBean
	AuthMailSender mailSender;

	long productId;
	long sourceId;
	String sourceName;

	@BeforeEach
	void setUp() {
		sourceName = "요약출처-" + UUID.randomUUID().toString().substring(0, 8);
		sourceId = jdbc.queryForObject(
				"INSERT INTO data_sources (name, source_type, usage_terms) VALUES (?, 'FILE', '테스트') RETURNING id",
				Long.class, sourceName);
		productId = product("ACTIVE");
	}

	/** 조회는 저장된 요약만 읽는다 */
	@AfterEach
	void neverCallsAi() {
		verify(client, never()).complete(any());
	}

	@Test
	@DisplayName("현재 요약을 문장 순서대로, 문장마다 근거 리뷰의 문장·작성일·출처와 분석 범위를 함께 준다")
	void ready() throws Exception {
		long r1 = analyzedReview(LocalDate.of(2026, 10, 1));
		long r2 = analyzedReview(null);
		long summaryId = summary("SUCCESS", true, 42, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 11, 30),
				Instant.parse("2026-12-01T00:00:00Z"));
		line(summaryId, 2, "둘째 문장", r2, "근거 나");
		line(summaryId, 1, "첫째 문장", r1, "근거 가", r2, "근거 다");
		line(summaryId, 3, "셋째 문장", r1, "근거 라");

		summaryOf(productId).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("READY"))
			.andExpect(jsonPath("$.lines", hasSize(3)))
			.andExpect(jsonPath("$.lines[0].lineNo").value(1))
			.andExpect(jsonPath("$.lines[0].content").value("첫째 문장"))
			.andExpect(jsonPath("$.lines[0].evidences", hasSize(2)))
			.andExpect(jsonPath("$.lines[0].evidences[0].reviewId").value(r1))
			.andExpect(jsonPath("$.lines[0].evidences[0].sentence").value("근거 가"))
			.andExpect(jsonPath("$.lines[0].evidences[0].writtenAt").value("2026-10-01"))
			.andExpect(jsonPath("$.lines[0].evidences[0].sourceName").value(sourceName))
			.andExpect(jsonPath("$.lines[0].evidences[1].reviewId").value(r2))
			.andExpect(jsonPath("$.lines[0].evidences[1].writtenAt").value(nullValue()))
			.andExpect(jsonPath("$.lines[1].content").value("둘째 문장"))
			.andExpect(jsonPath("$.lines[2].content").value("셋째 문장"))
			.andExpect(jsonPath("$.scope.reviewCount").value(42))
			.andExpect(jsonPath("$.scope.periodStart").value("2026-09-01"))
			.andExpect(jsonPath("$.scope.periodEnd").value("2026-11-30"))
			.andExpect(jsonPath("$.scope.analyzedAt").value("2026-12-01T00:00:00Z"));
	}

	@Test
	@DisplayName("지난 요약 이력과 그 뒤의 실패 기록이 있어도 현재 요약만 준다")
	void onlyCurrentEvenAfterFailure() throws Exception {
		long r1 = analyzedReview(null);
		long old = summary("SUCCESS", false, 3, null, null, Instant.parse("2026-11-01T00:00:00Z"));
		line(old, 1, "지난 문장", r1, "근거 가");
		long current = summary("SUCCESS", true, 5, null, null, Instant.parse("2026-11-15T00:00:00Z"));
		line(current, 1, "현재 문장", r1, "근거 나");
		summary("FAILED", false, 7, null, null, Instant.parse("2026-12-01T00:00:00Z"));

		summaryOf(productId).andExpect(jsonPath("$.status").value("READY"))
			.andExpect(jsonPath("$.lines", hasSize(1)))
			.andExpect(jsonPath("$.lines[0].content").value("현재 문장"))
			.andExpect(jsonPath("$.scope.reviewCount").value(5))
			.andExpect(jsonPath("$.scope.periodStart").value(nullValue()));
	}

	@Test
	@DisplayName("요약 실패 기록만 있으면 UNAVAILABLE(분석 불가)이고 문장과 분석 범위는 비운다")
	void unavailable() throws Exception {
		for (int i = 0; i < 3; i++) {
			analyzedReview(null);
		}
		summary("FAILED", false, 3, null, null, Instant.now());

		summaryOf(productId).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("UNAVAILABLE"))
			.andExpect(jsonPath("$.lines", hasSize(0)))
			.andExpect(jsonPath("$.scope").value(nullValue()));
	}

	@Test
	@DisplayName("근거 문장이 있는 분석 리뷰가 3건보다 적으면 NOT_ENOUGH_REVIEWS. 근거 없는 분석, 다른 프롬프트 버전, 분석 전 리뷰는 세지 않는다")
	void notEnoughReviews() throws Exception {
		analyzedReview(null);
		analyzedReview(null);
		analysis(review("DONE", null), ANALYSIS_VERSION, null);
		analysis(review("DONE", null), "review-v0", "근거");
		review("PENDING", null);

		summaryOf(productId).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("NOT_ENOUGH_REVIEWS"))
			.andExpect(jsonPath("$.lines", hasSize(0)))
			.andExpect(jsonPath("$.scope").value(nullValue()));
	}

	@Test
	@DisplayName("요약할 만큼 분석했지만 요약이 아직 없으면 PENDING")
	void pending() throws Exception {
		for (int i = 0; i < 3; i++) {
			analyzedReview(null);
		}

		summaryOf(productId).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("PENDING"))
			.andExpect(jsonPath("$.lines", hasSize(0)));
	}

	@Test
	@DisplayName("리뷰가 하나도 없는 상품은 NOT_ENOUGH_REVIEWS")
	void noReviews() throws Exception {
		summaryOf(productId).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NOT_ENOUGH_REVIEWS"));
	}

	@Test
	@DisplayName("숨김 상품과 없는 상품은 404")
	void hiddenOrMissingProduct() throws Exception {
		long hidden = product("HIDDEN");
		summaryOf(hidden).andExpect(status().isNotFound());
		summaryOf(Long.MAX_VALUE).andExpect(status().isNotFound());
	}

	private ResultActions summaryOf(long id) throws Exception {
		return mockMvc.perform(get("/api/products/{productId}/reviews/summary", id));
	}

	private long product(String productStatus) {
		long brandId = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"요약브랜드-" + UUID.randomUUID());
		return jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status, status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories LIMIT 1), ?, '요약상품', 20000, 'COMPLETE', ?, current_date, now(), now())
				RETURNING id
				""", Long.class, brandId, sourceId, productStatus);
	}

	private long review(String analysisStatus, LocalDate writtenAt) {
		return jdbc.queryForObject("""
				INSERT INTO reviews (product_id, data_source_id, external_id, content, written_at, analysis_status, created_at)
				VALUES (?, ?, ?, '본문', ?, ?, now())
				RETURNING id
				""", Long.class, productId, sourceId, UUID.randomUUID().toString(),
				writtenAt == null ? null : Date.valueOf(writtenAt), analysisStatus);
	}

	/** 근거 문장이 있는 분석 리뷰 (요약에 쓸 수 있는 리뷰) */
	private long analyzedReview(LocalDate writtenAt) {
		long reviewId = review("DONE", writtenAt);
		analysis(reviewId, ANALYSIS_VERSION, "근거");
		return reviewId;
	}

	private void analysis(long reviewId, String promptVersion, String evidence) {
		long analysisId = jdbc.queryForObject("""
				INSERT INTO review_analyses (review_id, prompt_version, model_name, sentiment, status, analyzed_at)
				VALUES (?, ?, 'test-model', 'POSITIVE', 'SUCCESS', now())
				RETURNING id
				""", Long.class, reviewId, promptVersion);
		jdbc.update(
				"INSERT INTO review_analysis_topics (analysis_id, topic, sentiment, evidence_sentence) VALUES (?, 'MOISTURE', 'POSITIVE', ?)",
				analysisId, evidence);
	}

	private long summary(String summaryStatus, boolean current, int reviewCount, LocalDate start, LocalDate end,
			Instant analyzedAt) {
		return jdbc.queryForObject("""
				INSERT INTO product_review_summaries (product_id, prompt_version, model_name, analyzed_review_count,
				                                      review_period_start, review_period_end, status, is_current, analyzed_at)
				VALUES (?, 'summary-v1', 'test-model', ?, ?, ?, ?, ?, ?)
				RETURNING id
				""", Long.class, productId, reviewCount, start == null ? null : Date.valueOf(start),
				end == null ? null : Date.valueOf(end), summaryStatus, current, Timestamp.from(analyzedAt));
	}

	/** @param evidences reviewId, 근거 문장 순서로 번갈아 */
	private void line(long summaryId, int lineNo, String content, Object... evidences) {
		long lineId = jdbc.queryForObject(
				"INSERT INTO review_summary_lines (summary_id, line_no, content) VALUES (?, ?, ?) RETURNING id",
				Long.class, summaryId, lineNo, content);
		for (int i = 0; i < evidences.length; i += 2) {
			jdbc.update("INSERT INTO review_summary_evidences (summary_line_id, review_id, sentence) VALUES (?, ?, ?)",
					lineId, evidences[i], evidences[i + 1]);
		}
	}
}
