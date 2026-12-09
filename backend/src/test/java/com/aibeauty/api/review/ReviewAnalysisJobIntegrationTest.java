package com.aibeauty.api.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.VerifiedEmails;
import com.aibeauty.api.global.ai.LlmClient;
import com.aibeauty.api.global.ai.LlmClient.LlmRequest;
import com.aibeauty.api.global.ai.LlmClient.LlmResponse;
import com.aibeauty.api.global.ai.LlmException;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;
import com.aibeauty.api.review.analysis.ReviewResponseSchemas;
import com.aibeauty.api.review.application.ReviewAnalysisJob;
import com.aibeauty.api.review.application.ReviewAnalysisRunner;

import jakarta.servlet.http.Cookie;

/**
 * 리뷰 분석 실행 (FR-REV-02~05, FR-ADM-07, NFR-PERF-04): 실행기, 관리자 API, 주기 작업, 등록 직후 실행.
 * 테스트 프로필은 AI 작업을 부른 스레드에서 바로 실행하므로(app.ai.async=false) 요청이 끝나면 결과를 바로 확인할 수 있다.
 * 실제 AI는 부르지 않는다. 가짜 LlmClient가 보낸 리뷰를 읽어 형식에 맞는 응답을 만든다 (리뷰 본문 = 근거 문장).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = { "app.ai.provider=claude", "app.ai.api-key=test-not-a-real-key",
		"app.ai.monthly-budget-usd=1", "app.ai.analysis.run-after-import=true" })
class ReviewAnalysisJobIntegrationTest {

	private static final String MODEL = "claude-opus-5-5";
	private static final Pattern REVIEW_BLOCK = Pattern.compile("<review id=\"(\\d+)\">\\n(.*?)\\n</review>",
			Pattern.DOTALL);
	private static final Pattern SUMMARY_LINE = Pattern.compile("^\\[[^\\]]*\\] (.+)$", Pattern.MULTILINE);

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	ReviewAnalysisRunner runner;

	@Autowired
	ReviewAnalysisJob job;

	@MockitoBean
	LlmClient client;

	@MockitoBean
	AuthMailSender mailSender;

	String brand;
	String productName;
	long productId;
	long sourceId;

	@BeforeEach
	void setUp() {
		jdbc.update("DELETE FROM ai_usage_logs");
		// 실행은 DB 전체의 대기·실패 리뷰를 다루므로, 다른 테스트가 남긴 리뷰는 이 테스트 대상에서 뺀다
		jdbc.update("UPDATE reviews SET analysis_status = 'EXCLUDED' WHERE analysis_status IN ('PENDING', 'FAILED')");
		sourceId = jdbc.queryForObject(
				"INSERT INTO data_sources (name, source_type, usage_terms) VALUES (?, 'FILE', '테스트') RETURNING id",
				Long.class, "실행출처-" + UUID.randomUUID());
		brand = "실행브랜드-" + UUID.randomUUID();
		productName = "실행상품";
		long brandId = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class, brand);
		productId = jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status, status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories LIMIT 1), ?, ?, 20000, 'COMPLETE', 'ACTIVE', current_date, now(), now())
				RETURNING id
				""", Long.class, brandId, sourceId, productName);
		when(client.complete(any())).thenAnswer(inv -> fakeAnswer(inv.getArgument(0)));
	}

	@Test
	@DisplayName("관리자 실행 요청은 202로 답하고, 대기 리뷰를 묶음(20건)으로 끝까지 분석한 뒤 상품 요약을 만든다. 상태 API로 결과를 본다")
	void runsAllBatchesThenSummarizes() throws Exception {
		List<Long> ids = new ArrayList<>();
		for (int i = 1; i <= 25; i++) {
			ids.add(review("후기 " + i + ".", "PENDING"));
		}
		Cookie admin = admin();

		mockMvc.perform(post("/api/admin/reviews/analysis/run").header("X-Requested-With", "fetch").cookie(admin))
			.andExpect(status().isAccepted());

		assertThat(ids).allSatisfy(id -> assertThat(reviewStatus(id)).isEqualTo("DONE"));
		assertThat(jdbc.queryForObject(
				"SELECT count(*) FROM product_review_summaries WHERE product_id = ? AND is_current AND status = 'SUCCESS'",
				Integer.class, productId)).isEqualTo(1);
		mockMvc.perform(get("/api/admin/reviews/analysis/status").cookie(admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.running").value(false))
			.andExpect(jsonPath("$.reviews.pending").value(0))
			.andExpect(jsonPath("$.lastRun.batches").value(2))
			.andExpect(jsonPath("$.lastRun.done").value(25))
			.andExpect(jsonPath("$.lastRun.stopReason").isEmpty());

		// 새로 분석된 리뷰가 없으면 다시 실행해도 요약을 또 만들지 않는다
		runner.trigger();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM product_review_summaries WHERE product_id = ?",
				Integer.class, productId)).isEqualTo(1);
	}

	@Test
	@DisplayName("실행하면 비교 화면용 주제별 경향 집계를 주제 6개 모두 세고, 새 분석이 없으면 다시 세지 않으며, 새 리뷰가 분석되면 다시 센다")
	void refreshesTopicStats() throws Exception {
		for (int i = 1; i <= 3; i++) {
			review("집계 후기 " + i + ".", "PENDING");
		}
		runner.trigger();

		assertThat(jdbc.queryForList("SELECT topic FROM product_review_stats WHERE product_id = ? ORDER BY topic",
				String.class, productId)).containsExactly("FEEL", "LASTING", "MOISTURE", "PRICE", "SCENT", "TEXTURE");
		assertThat(stat("MOISTURE")).isEqualTo("3/0/0");
		assertThat(stat("SCENT")).isEqualTo("0/0/0");
		java.sql.Timestamp firstUpdatedAt = jdbc.queryForObject(
				"SELECT max(updated_at) FROM product_review_stats WHERE product_id = ?", java.sql.Timestamp.class, productId);

		runner.trigger();
		assertThat(jdbc.queryForObject("SELECT max(updated_at) FROM product_review_stats WHERE product_id = ?",
				java.sql.Timestamp.class, productId)).isEqualTo(firstUpdatedAt);

		review("집계 후기 4.", "PENDING");
		runner.trigger();
		assertThat(stat("MOISTURE")).isEqualTo("4/0/0");
	}

	@Test
	@DisplayName("AI를 쓸 수 없으면 첫 묶음에서 멈추고 리뷰는 대기로 남기며 요약도 시도하지 않는다")
	void stopsWhenUnavailable() throws Exception {
		long r1 = review("후기 하나.", "PENDING");
		doThrow(LlmException.unavailable("AI 인증 실패", null)).when(client).complete(any());

		runner.trigger();

		verify(client, times(1)).complete(any());
		assertThat(reviewStatus(r1)).isEqualTo("PENDING");
		assertThat(runner.lastRun()).get()
			.satisfies(run -> {
				assertThat(run.stopReason()).isEqualTo("AI 인증 실패");
				assertThat(run.pending()).isEqualTo(1);
				assertThat(run.summariesCreated()).isZero();
			});
	}

	@Test
	@DisplayName("AI API 장애(5xx만 이어짐)면 첫 묶음에서 멈추고 뒤 묶음은 보내지 않으며, 모든 리뷰가 대기로 남는다")
	void stopsOnOutage() {
		List<Long> ids = new ArrayList<>();
		for (int i = 1; i <= 25; i++) {
			ids.add(review("후기 " + i + ".", "PENDING"));
		}
		doThrow(LlmException.serviceError("AI API 서버 오류 (503)", null, null)).when(client).complete(any());

		runner.trigger();

		// 첫 묶음의 3번 시도뿐이다. 두 번째 묶음과 요약은 보내지 않는다
		verify(client, times(3)).complete(any());
		assertThat(ids).allSatisfy(id -> assertThat(reviewStatus(id)).isEqualTo("PENDING"));
		assertThat(runner.lastRun()).get().satisfies(run -> {
			assertThat(run.batches()).isEqualTo(1);
			assertThat(run.failed()).isZero();
			assertThat(run.pending()).isEqualTo(20);
			assertThat(run.stopReason()).startsWith("AI API 장애로 보여 멈춤");
		});
	}

	@Test
	@DisplayName("실행 중에는 새 실행·재분석 요청을 거절(409)하고, 주기 작업도 건너뛴다. 끝나면 다시 받는다")
	void rejectsWhileRunning() throws Exception {
		long failed = review("실패했던 후기.", "FAILED");
		review("후기 하나.", "PENDING");
		Cookie admin = admin();
		AtomicReference<Integer> nestedStatus = new AtomicReference<>();
		doAnswer(inv -> {
			if (nestedStatus.get() == null) {
				assertThat(runner.isRunning()).isTrue();
				nestedStatus.set(mockMvc
					.perform(post("/api/admin/reviews/analysis/run").header("X-Requested-With", "fetch").cookie(admin))
					.andReturn()
					.getResponse()
					.getStatus());
				assertThatThrownBy(runner::retryFailed).isInstanceOf(BusinessException.class);
				job.run();
			}
			return fakeAnswer(inv.getArgument(0));
		}).when(client).complete(any());

		assertThat(runner.trigger()).isTrue();

		assertThat(nestedStatus.get()).isEqualTo(409);
		assertThat(reviewStatus(failed)).as("실행 중 재분석 요청은 실패 리뷰를 건드리지 않는다").isEqualTo("FAILED");
		assertThat(runner.isRunning()).isFalse();
		mockMvc.perform(post("/api/admin/reviews/analysis/run").header("X-Requested-With", "fetch").cookie(admin))
			.andExpect(status().isAccepted());
	}

	@Test
	@DisplayName("실패 재분석: 실패한 리뷰를 대기로 돌린 수를 202로 답하고, 다시 분석해 DONE으로 바꾼다")
	void retriesFailedReviews() throws Exception {
		long failed = review("실패했던 후기.", "FAILED");

		mockMvc.perform(post("/api/admin/reviews/analysis/retry-failed").header("X-Requested-With", "fetch")
			.cookie(admin())).andExpect(status().isAccepted()).andExpect(jsonPath("$.requeued").value(1));

		assertThat(reviewStatus(failed)).isEqualTo("DONE");
	}

	@Test
	@DisplayName("요약이 실패한 상품은 주기 실행에서는 다시 시도하지 않고, 재분석 요청 때 다시 시도해 성공하면 현재 요약이 된다")
	void retriesFailedSummaryOnRequest() throws Exception {
		for (int i = 1; i <= 3; i++) {
			review("후기 " + i + ".", "PENDING");
		}
		doAnswer(inv -> {
			LlmRequest request = inv.getArgument(0);
			return request.jsonSchema().equals(ReviewResponseSchemas.summary())
					? new LlmResponse("{\"lines\":[]}", MODEL, 10, 5) : fakeAnswer(request);
		}).when(client).complete(any());
		runner.trigger();
		assertThat(summaryStatuses()).containsExactly("FAILED/false");
		// 다른 테스트가 남긴 실패 요약은 이 테스트 대상에서 뺀다 (실패 요약에는 줄·근거가 없다)
		jdbc.update("DELETE FROM product_review_summaries WHERE status = 'FAILED' AND product_id <> ?", productId);
		doAnswer(inv -> fakeAnswer(inv.getArgument(0))).when(client).complete(any());

		runner.trigger();
		assertThat(summaryStatuses()).as("새로 분석된 리뷰가 없으면 주기 실행은 실패한 요약을 다시 시도하지 않는다")
			.containsExactly("FAILED/false");

		mockMvc
			.perform(post("/api/admin/reviews/analysis/retry-failed").header("X-Requested-With", "fetch")
				.cookie(admin()))
			.andExpect(status().isAccepted())
			.andExpect(jsonPath("$.requeued").value(0))
			.andExpect(jsonPath("$.summariesRequeued").value(1));

		assertThat(summaryStatuses()).containsExactly("FAILED/false", "SUCCESS/true");
		assertThat(runner.lastRun()).get().satisfies(run -> assertThat(run.summariesCreated()).isEqualTo(1));
	}

	@Test
	@DisplayName("리뷰 파일을 등록하면 커밋 뒤 바로 분석한다. 검사만(dryRun) 하면 실행하지 않는다")
	void runsAfterImport() throws Exception {
		Cookie admin = admin();
		MockMultipartFile file = new MockMultipartFile("file", "reviews.tsv", "text/tab-separated-values",
				String.join("\n", "brand\tproduct\texternal_id\tcontent\trating\tskin_type\twritten_at",
						String.join("\t", brand, productName, "imp-1", "등록한 후기.", "", "", ""))
					.getBytes(StandardCharsets.UTF_8));

		mockMvc.perform(importRequest(file, admin).param("dryRun", "true")).andExpect(status().isOk());
		verify(client, never()).complete(any());

		mockMvc.perform(importRequest(file, admin)).andExpect(jsonPath("$.saved").value(true));
		assertThat(jdbc.queryForObject("SELECT analysis_status FROM reviews WHERE data_source_id = "
				+ "(SELECT id FROM data_sources WHERE name = ?) AND external_id = 'imp-1'", String.class,
				"등록출처-" + brand)).isEqualTo("DONE");
	}

	@Test
	@DisplayName("일반 회원은 분석 관리 API를 쓸 수 없고, 사용자용 리뷰 조회는 AI를 부르지 않는다 (NFR-PERF-04)")
	void adminOnlyAndUserApisDoNotCallAi() throws Exception {
		review("후기 하나.", "PENDING");
		Cookie member = member();

		mockMvc.perform(post("/api/admin/reviews/analysis/run").header("X-Requested-With", "fetch").cookie(member))
			.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/admin/reviews/analysis/status").cookie(member)).andExpect(status().isForbidden());
		mockMvc.perform(get("/api/products/{id}/reviews", productId)).andExpect(status().isOk());

		verify(client, never()).complete(any());
	}

	// --- helpers ---

	/** 보낸 리뷰를 읽어 형식에 맞는 응답을 만든다. 근거 문장은 보낸 문장 그대로 */
	private static LlmResponse fakeAnswer(LlmRequest request) {
		List<String> items = new ArrayList<>();
		Matcher block = REVIEW_BLOCK.matcher(request.user());
		boolean summary = request.jsonSchema().equals(ReviewResponseSchemas.summary());
		while (block.find()) {
			long id = Long.parseLong(block.group(1));
			if (summary) {
				Matcher line = SUMMARY_LINE.matcher(block.group(2));
				if (line.find() && items.size() < 3) {
					items.add("{\"text\":\"후기 경향 %d\",\"evidence\":[{\"reviewId\":%d,\"sentence\":\"%s\"}]}"
						.formatted(items.size() + 1, id, line.group(1)));
				}
			}
			else {
				items.add("""
						{"id":%d,"sentiment":"POSITIVE","topics":[{"topic":"MOISTURE","sentiment":"POSITIVE","evidence":"%s"}],
						 "concerns":[]}""".formatted(id, block.group(2).strip()));
			}
		}
		String json = summary ? "{\"lines\":[" + String.join(",", items) + "]}"
				: "{\"reviews\":[" + String.join(",", items) + "]}";
		return new LlmResponse(json, MODEL, 100, 50);
	}

	private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder importRequest(
			MockMultipartFile file, Cookie admin) {
		return multipart("/api/admin/reviews/import").file(file)
			.param("sourceName", "등록출처-" + brand)
			.param("usageTerms", "내부 분석용으로만 사용")
			.header("X-Requested-With", "fetch")
			.cookie(admin);
	}

	private long review(String content, String analysisStatus) {
		return jdbc.queryForObject("""
				INSERT INTO reviews (product_id, data_source_id, external_id, content, analysis_status, created_at)
				VALUES (?, ?, ?, ?, ?, now()) RETURNING id
				""", Long.class, productId, sourceId, UUID.randomUUID().toString(), content, analysisStatus);
	}

	/** 이 상품의 요약 시도 (상태/현재 요약 여부), 오래된 것부터 */
	private List<String> summaryStatuses() {
		return jdbc.queryForList("SELECT status || '/' || is_current FROM product_review_summaries WHERE product_id = ? ORDER BY id",
				String.class, productId);
	}

	/** 이 상품의 주제 집계 (긍정/중립/부정) */
	private String stat(String topic) {
		return jdbc.queryForObject("""
				SELECT positive_count || '/' || neutral_count || '/' || negative_count
				FROM product_review_stats WHERE product_id = ? AND topic = ?
				""", String.class, productId, topic);
	}

	private String reviewStatus(long reviewId) {
		return jdbc.queryForObject("SELECT analysis_status FROM reviews WHERE id = ?", String.class, reviewId);
	}

	private Cookie member() throws Exception {
		String email = "job-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
		return mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getCookie(AuthCookies.ACCESS_TOKEN);
	}

	/** 관리자 권한은 로그인할 때 토큰에 담기므로 권한을 준 뒤 다시 로그인한다 */
	private Cookie admin() throws Exception {
		String email = "job-admin-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
		mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated());
		jdbc.update("UPDATE users SET role = 'ADMIN' WHERE email = ?", email);
		return mockMvc
			.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getCookie(AuthCookies.ACCESS_TOKEN);
	}
}
