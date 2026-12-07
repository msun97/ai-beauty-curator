package com.aibeauty.api.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.global.ai.LlmClient;
import com.aibeauty.api.global.ai.LlmClient.LlmRequest;
import com.aibeauty.api.global.ai.LlmClient.LlmResponse;
import com.aibeauty.api.global.ai.LlmException;
import com.aibeauty.api.global.ai.RetryBackoff;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.review.application.ReviewAnalysisService;
import com.aibeauty.api.review.application.ReviewAnalysisService.BatchResult;
import com.aibeauty.api.review.application.ReviewSummaryService;
import com.aibeauty.api.review.application.ReviewSummaryService.Outcome;
import com.aibeauty.api.review.application.ReviewSummaryService.Status;

/**
 * 리뷰 분석·세 줄 요약 실행 (FR-REV-02~07, NFR-AI-04). 실제 AI는 부르지 않고 LlmClient 목(mock)이 정해진 응답을 돌려준다.
 * 리뷰 본문과 AI 응답은 모두 형식 확인용 문자열이며 실제 리뷰나 실제 응답이 아니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = { "app.ai.provider=claude", "app.ai.api-key=test-not-a-real-key",
		"app.ai.monthly-budget-usd=1" })
class ReviewAnalysisIntegrationTest {

	private static final String MODEL = "claude-opus-5-5";

	@Autowired
	ReviewAnalysisService analysisService;

	@Autowired
	ReviewSummaryService summaryService;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	LlmClient client;

	@MockitoBean
	AuthMailSender mailSender;

	/** 재시도 대기가 언제 끼어드는지 확인한다 (테스트 프로필은 대기 0초) */
	@MockitoSpyBean
	RetryBackoff backoff;

	long productId;
	long sourceId;

	@BeforeEach
	void setUp() {
		jdbc.update("DELETE FROM ai_usage_logs");
		// 분석은 DB 전체의 대기 리뷰를 꺼내므로, 다른 테스트가 남긴 대기 리뷰는 이 테스트 대상에서 뺀다
		jdbc.update("UPDATE reviews SET analysis_status = 'EXCLUDED' WHERE analysis_status = 'PENDING'");
		sourceId = jdbc.queryForObject(
				"INSERT INTO data_sources (name, source_type, usage_terms) VALUES (?, 'FILE', '테스트') RETURNING id",
				Long.class, "분석출처-" + UUID.randomUUID());
		long brandId = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"분석브랜드-" + UUID.randomUUID());
		productId = jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status, status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories LIMIT 1), ?, '분석상품', 20000, 'COMPLETE', 'ACTIVE', current_date, now(), now())
				RETURNING id
				""", Long.class, brandId, sourceId);
	}

	// --- 리뷰별 분석 ---

	@Test
	@DisplayName("대기 리뷰를 분석해 결과·주제·피부 고민을 저장하고 DONE으로 바꾼다. 가릴 수 없는 리뷰는 보내지 않고 EXCLUDED")
	void analyzesBatch() {
		long r1 = review("문장 가. 문장 나.", LocalDate.of(2026, 11, 1));
		long r2 = review("문장 다.", null);
		long excluded = review("카톡 아이디 남겨요", null);
		when(client.complete(any())).thenReturn(response(analysis(ok(r1, "문장 나."), ok(r2, "문장 다."))));

		BatchResult result = analysisService.analyzeNextBatch();

		assertThat(result).extracting(BatchResult::requested, BatchResult::done, BatchResult::failed,
				BatchResult::excluded).containsExactly(3, 2, 0, 1);
		assertThat(status(r1)).isEqualTo("DONE");
		assertThat(status(r2)).isEqualTo("DONE");
		assertThat(status(excluded)).isEqualTo("EXCLUDED");
		assertThat(sentRequest().user()).contains("문장 가.").doesNotContain("카톡");

		Map<String, Object> analysis = jdbc.queryForMap("SELECT * FROM review_analyses WHERE review_id = ?", r1);
		assertThat(analysis).containsEntry("prompt_version", "review-v1")
			.containsEntry("model_name", MODEL)
			.containsEntry("sentiment", "POSITIVE")
			.containsEntry("status", "SUCCESS");
		assertThat(jdbc.queryForMap("SELECT topic, sentiment, evidence_sentence FROM review_analysis_topics WHERE analysis_id = ?",
				analysis.get("id"))).containsEntry("topic", "MOISTURE").containsEntry("evidence_sentence", "문장 나.");
		assertThat(jdbc.queryForObject("""
				SELECT c.code FROM review_analysis_concerns rc JOIN skin_concerns c ON c.id = rc.concern_id
				WHERE rc.analysis_id = ?""", String.class, analysis.get("id"))).isEqualTo("DRYNESS");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM ai_usage_logs", Integer.class)).isEqualTo(1);
	}

	@Test
	@DisplayName("검사에 실패한 리뷰만 다시 보내고, 다시 성공하면 DONE")
	void retriesOnlyFailedReviews() {
		long r1 = review("문장 가.", null);
		long r2 = review("문장 나.", null);
		when(client.complete(any())).thenReturn(response(analysis(ok(r1, "문장 가."), ok(r2, "지어낸 문장"))))
			.thenReturn(response(analysis(ok(r2, "문장 나."))));

		BatchResult result = analysisService.analyzeNextBatch();

		assertThat(result.done()).isEqualTo(2);
		ArgumentCaptor<LlmRequest> sent = ArgumentCaptor.forClass(LlmRequest.class);
		verify(client, times(2)).complete(sent.capture());
		assertThat(sent.getAllValues().get(1).user()).contains("id=\"" + r2 + "\"").doesNotContain("id=\"" + r1 + "\"");
		assertThat(status(r2)).isEqualTo("DONE");
		verify(backoff, never()).pause(anyInt(), any());
	}

	@Test
	@DisplayName("일시적 오류 뒤에는 서버가 알려준 대기 시간을 넘겨 기다린 다음 다시 보낸다")
	void pausesBeforeRetryingTransientFailure() {
		long r1 = review("문장 가.", null);
		doNothing().when(backoff).pause(anyInt(), any());
		when(client.complete(any()))
			.thenThrow(LlmException.serviceError("AI API 호출 한도 초과 (429)", Duration.ofSeconds(5), null))
			.thenReturn(response(analysis(ok(r1, "문장 가."))));

		BatchResult result = analysisService.analyzeNextBatch();

		assertThat(result.done()).isEqualTo(1);
		verify(backoff).pause(1, Duration.ofSeconds(5));
		assertThat(status(r1)).isEqualTo("DONE");
	}

	@Test
	@DisplayName("재시도 대기 중 작업이 중단되면 더 보내지 않고 리뷰를 대기로 둔다")
	void interruptedPauseKeepsPending() {
		long r1 = review("문장 가.", null);
		doThrow(LlmException.unavailable("재시도 대기 중 작업이 중단됨", null)).when(backoff).pause(anyInt(), any());
		when(client.complete(any())).thenThrow(new LlmException("AI API 서버 오류 (500)", true));

		BatchResult result = analysisService.analyzeNextBatch();

		verify(client, times(1)).complete(any());
		assertThat(result.unavailable()).isTrue();
		assertThat(result.pending()).isEqualTo(1);
		assertThat(status(r1)).isEqualTo("PENDING");
	}

	@Test
	@DisplayName("다시 보낼 수 있는 실패(응답 끊김)가 첫 시도 포함 3번 이어지면 FAILED로 사유를 남기고, 다시 대기로 돌려 성공하면 실패 기록을 성공으로 덮는다")
	void failsAfterMaxAttemptsThenReanalyzes() {
		long r1 = review("문장 가.", null);
		when(client.complete(any())).thenThrow(new LlmException("응답이 최대 토큰에서 끊김", true));

		BatchResult result = analysisService.analyzeNextBatch();

		assertThat(result.failed()).isEqualTo(1);
		verify(client, times(3)).complete(any());
		// 마지막 시도 뒤에는 기다리지 않는다
		verify(backoff, times(2)).pause(anyInt(), any());
		assertThat(status(r1)).isEqualTo("FAILED");
		assertThat(jdbc.queryForMap("SELECT status, error_message, sentiment FROM review_analyses WHERE review_id = ?", r1))
			.containsEntry("status", "FAILED")
			.containsEntry("error_message", "응답이 최대 토큰에서 끊김")
			.containsEntry("sentiment", null);

		jdbc.update("UPDATE reviews SET analysis_status = 'PENDING' WHERE id = ?", r1);
		org.mockito.Mockito.reset(client);
		when(client.complete(any())).thenReturn(response(analysis(ok(r1, "문장 가."))));
		analysisService.analyzeNextBatch();

		assertThat(status(r1)).isEqualTo("DONE");
		assertThat(jdbc.queryForObject("SELECT status FROM review_analyses WHERE review_id = ?", String.class, r1))
			.isEqualTo("SUCCESS");
	}

	@Test
	@DisplayName("응답 없이 AI 서비스 쪽 오류(5xx)만 3번 이어지면 장애로 보고 리뷰를 실패로 남기지 않고 대기로 둔다")
	void outageKeepsPending() {
		long r1 = review("문장 가.", null);
		when(client.complete(any())).thenThrow(LlmException.serviceError("AI API 서버 오류 (500)", null, null));

		BatchResult result = analysisService.analyzeNextBatch();

		verify(client, times(3)).complete(any());
		assertThat(result.unavailable()).isTrue();
		assertThat(result.pending()).isEqualTo(1);
		assertThat(result.failed()).isZero();
		assertThat(result.stopReason()).isEqualTo("AI API 장애로 보여 멈춤 (AI API 서버 오류 (500))");
		assertThat(status(r1)).isEqualTo("PENDING");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM review_analyses WHERE review_id = ?", Integer.class, r1))
			.isZero();
	}

	@Test
	@DisplayName("서비스 오류 뒤에 응답이 한 번이라도 오면 장애가 아니다: 끝내 검사를 통과하지 못한 리뷰는 FAILED")
	void responseAfterServiceErrorIsNotOutage() {
		long r1 = review("문장 가.", null);
		when(client.complete(any())).thenThrow(LlmException.serviceError("AI API 서버 오류 (500)", null, null))
			.thenReturn(response(analysis(ok(r1, "지어낸 문장"))));

		BatchResult result = analysisService.analyzeNextBatch();

		verify(client, times(3)).complete(any());
		assertThat(result.unavailable()).isFalse();
		assertThat(result.failed()).isEqualTo(1);
		assertThat(status(r1)).isEqualTo("FAILED");
	}

	@Test
	@DisplayName("거절처럼 다시 해도 소용없는 실패는 한 번만 시도하고 FAILED")
	void nonRetryableStops() {
		long r1 = review("문장 가.", null);
		when(client.complete(any())).thenThrow(new LlmException("AI가 분석을 거절함", false));

		BatchResult result = analysisService.analyzeNextBatch();

		verify(client, times(1)).complete(any());
		assertThat(result.stopReason()).isEqualTo("AI가 분석을 거절함");
		assertThat(result.unavailable()).isFalse();
		assertThat(status(r1)).isEqualTo("FAILED");
	}

	@Test
	@DisplayName("월 비용 상한에 닿으면 AI를 부르지 않고 리뷰를 대기로 둔다")
	void budgetKeepsPending() {
		long r1 = review("문장 가.", null);
		jdbc.update("INSERT INTO ai_usage_logs (job_type, model_name, cost_usd, status, created_at) "
				+ "VALUES ('REVIEW_ANALYSIS', ?, 1.0, 'SUCCESS', ?)", MODEL, Timestamp.from(Instant.now()));

		BatchResult result = analysisService.analyzeNextBatch();

		verify(client, never()).complete(any());
		assertThat(result.unavailable()).isTrue();
		assertThat(result.pending()).isEqualTo(1);
		assertThat(status(r1)).isEqualTo("PENDING");
	}

	// --- 세 줄 요약 ---

	@Test
	@DisplayName("근거 문장이 있는 분석 리뷰가 3건보다 적으면 AI를 부르지 않는다")
	void summaryNeedsThreeReviews() {
		analyzed("문장 가.", LocalDate.of(2026, 11, 1));
		analyzed("문장 나.", LocalDate.of(2026, 11, 2));

		Outcome outcome = summaryService.summarize(productId);

		assertThat(outcome.status()).isEqualTo(Status.NOT_ENOUGH_REVIEWS);
		verify(client, never()).complete(any());
	}

	@Test
	@DisplayName("요약을 리뷰 수·기간과 함께 현재 요약으로 저장하고, 새 요약이 생기면 이전 요약은 이력으로 남긴다")
	void savesSummary() {
		long r1 = analyzed("문장 가.", LocalDate.of(2026, 10, 1));
		long r2 = analyzed("문장 나.", LocalDate.of(2026, 11, 15));
		long r3 = analyzed("문장 다.", null);
		when(client.complete(any())).thenReturn(response(summary(r1, "문장 가.", r2, "문장 나.", r3, "문장 다.")));

		assertThat(summaryService.summarize(productId).status()).isEqualTo(Status.CREATED);
		assertThat(summaryService.summarize(productId).status()).isEqualTo(Status.CREATED);

		List<Map<String, Object>> summaries = jdbc.queryForList(
				"SELECT * FROM product_review_summaries WHERE product_id = ? ORDER BY id", productId);
		assertThat(summaries).hasSize(2);
		assertThat(summaries.get(0)).containsEntry("is_current", false);
		Map<String, Object> current = summaries.get(1);
		assertThat(current).containsEntry("is_current", true)
			.containsEntry("status", "SUCCESS")
			.containsEntry("prompt_version", "summary-v1")
			.containsEntry("analyzed_review_count", 3);
		assertThat(current.get("review_period_start").toString()).isEqualTo("2026-10-01");
		assertThat(current.get("review_period_end").toString()).isEqualTo("2026-11-15");
		assertThat(jdbc.queryForList("""
				SELECT l.line_no, e.review_id, e.sentence FROM review_summary_lines l
				JOIN review_summary_evidences e ON e.summary_line_id = l.id
				WHERE l.summary_id = ? ORDER BY l.line_no""", current.get("id")))
			.extracting(row -> row.get("review_id"))
			.containsExactly(r1, r2, r3);
	}

	@Test
	@DisplayName("요약이 끝내 검사를 통과하지 못하면(단정 표현) 실패 기록만 남기고 기존 현재 요약을 유지한다")
	void failedSummaryKeepsCurrent() {
		long r1 = analyzed("문장 가.", null);
		long r2 = analyzed("문장 나.", null);
		long r3 = analyzed("문장 다.", null);
		String good = summary(r1, "문장 가.", r2, "문장 나.", r3, "문장 다.");
		when(client.complete(any())).thenReturn(response(good));
		summaryService.summarize(productId);
		when(client.complete(any())).thenReturn(response(good.replace("촉촉하다는 후기가 많아요", "트러블을 치료해 줘요")));

		Outcome outcome = summaryService.summarize(productId);

		assertThat(outcome.status()).isEqualTo(Status.FAILED);
		assertThat(outcome.failure()).contains("단정 표현");
		assertThat(jdbc.queryForList(
				"SELECT status, is_current FROM product_review_summaries WHERE product_id = ? ORDER BY id", productId))
			.extracting(row -> row.get("status") + "/" + row.get("is_current"))
			.containsExactly("SUCCESS/true", "FAILED/false");
	}

	@Test
	@DisplayName("요약도 일시적 오류 뒤에 기다렸다가 다시 보내 성공하면 저장한다")
	void summaryPausesBeforeRetry() {
		long r1 = analyzed("문장 가.", null);
		long r2 = analyzed("문장 나.", null);
		long r3 = analyzed("문장 다.", null);
		doNothing().when(backoff).pause(anyInt(), any());
		when(client.complete(any())).thenThrow(LlmException.serviceError("AI API 서버 오류 (529)", null, null))
			.thenReturn(response(summary(r1, "문장 가.", r2, "문장 나.", r3, "문장 다.")));

		assertThat(summaryService.summarize(productId).status()).isEqualTo(Status.CREATED);
		verify(backoff).pause(1, null);
	}

	@Test
	@DisplayName("요약도 서비스 오류만 이어지면 실패 기록을 남기지 않아(UNAVAILABLE) 다음 실행에서 다시 시도된다")
	void summaryOutageLeavesNoFailureRecord() {
		analyzed("문장 가.", null);
		analyzed("문장 나.", null);
		analyzed("문장 다.", null);
		when(client.complete(any())).thenThrow(LlmException.serviceError("AI API 연결 오류 또는 시간 초과", null, null));

		Outcome outcome = summaryService.summarize(productId);

		verify(client, times(3)).complete(any());
		assertThat(outcome.status()).isEqualTo(Status.UNAVAILABLE);
		assertThat(jdbc.queryForObject("SELECT count(*) FROM product_review_summaries WHERE product_id = ?",
				Integer.class, productId)).isZero();
	}

	// --- helpers ---

	private long review(String content, LocalDate writtenAt) {
		return jdbc.queryForObject("""
				INSERT INTO reviews (product_id, data_source_id, external_id, content, written_at, analysis_status, created_at)
				VALUES (?, ?, ?, ?, ?, 'PENDING', now()) RETURNING id
				""", Long.class, productId, sourceId, UUID.randomUUID().toString(), content,
				writtenAt == null ? null : java.sql.Date.valueOf(writtenAt));
	}

	/** 분석이 끝난 리뷰 (근거 문장 = 본문) */
	private long analyzed(String content, LocalDate writtenAt) {
		long id = review(content, writtenAt);
		org.mockito.Mockito.reset(client);
		when(client.complete(any())).thenReturn(response(analysis(ok(id, content))));
		analysisService.analyzeNextBatch();
		org.mockito.Mockito.reset(client);
		return id;
	}

	private String status(long reviewId) {
		return jdbc.queryForObject("SELECT analysis_status FROM reviews WHERE id = ?", String.class, reviewId);
	}

	private LlmRequest sentRequest() {
		ArgumentCaptor<LlmRequest> captor = ArgumentCaptor.forClass(LlmRequest.class);
		verify(client).complete(captor.capture());
		return captor.getValue();
	}

	private static LlmResponse response(String json) {
		return new LlmResponse(json, MODEL, 100, 50);
	}

	private static String analysis(String... reviews) {
		return "{\"reviews\":[" + String.join(",", reviews) + "]}";
	}

	private static String ok(long id, String evidence) {
		return """
				{"id":%d,"sentiment":"POSITIVE","topics":[{"topic":"MOISTURE","sentiment":"POSITIVE","evidence":"%s"}],
				 "concerns":[{"code":"DRYNESS","sentiment":"POSITIVE"}]}""".formatted(id, evidence);
	}

	private static String summary(long r1, String s1, long r2, String s2, long r3, String s3) {
		return """
				{"lines":[{"text":"촉촉하다는 후기가 많아요","evidence":[{"reviewId":%d,"sentence":"%s"}]},
				          {"text":"발림성이 좋다는 의견이 있어요","evidence":[{"reviewId":%d,"sentence":"%s"}]},
				          {"text":"가격은 의견이 갈려요","evidence":[{"reviewId":%d,"sentence":"%s"}]}]}"""
			.formatted(r1, s1, r2, s2, r3, s3);
	}
}
