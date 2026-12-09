package com.aibeauty.api.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.VerifiedEmails;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;
import com.aibeauty.api.review.analysis.ReviewResponseValidator;

import jakarta.servlet.http.Cookie;

/**
 * 리뷰 파일 일괄 등록(FR-ADM-05)과 리뷰 목록(FR-REV-01, 08).
 * 본문은 형식 확인용 문자열이며 실제 리뷰 데이터가 아니다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReviewApiIntegrationTest {

	private static final String IMPORT_PATH = "/api/admin/reviews/import";
	private static final String HEADER = "brand\tproduct\texternal_id\tcontent\trating\tskin_type\twritten_at";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	AuthMailSender mailSender;

	String brand;
	String productName;
	long productId;
	String sourceName;

	@BeforeEach
	void setUp() {
		brand = "리뷰브랜드-" + UUID.randomUUID().toString().substring(0, 8);
		productName = "리뷰상품-" + UUID.randomUUID().toString().substring(0, 8);
		productId = product(brand, productName, "ACTIVE");
		sourceName = "리뷰출처-" + UUID.randomUUID().toString().substring(0, 8);
	}

	@Test
	@DisplayName("관리자만 등록할 수 있다")
	void adminOnly() throws Exception {
		MockMultipartFile file = tsv(HEADER, row("r-1", "본문 하나", "", "", ""));
		mockMvc.perform(multipart(IMPORT_PATH).file(file).param("sourceName", sourceName).header("X-Requested-With", "fetch"))
			.andExpect(status().isUnauthorized());
		mockMvc
			.perform(multipart(IMPORT_PATH).file(file)
				.param("sourceName", sourceName)
				.header("X-Requested-With", "fetch")
				.cookie(member()))
			.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("등록하면 분석 대기 상태로 저장되고, 출처와 이용 조건이 기록된다. 같은 파일을 다시 올리면 모두 건너뛴다")
	void importsAndSkipsDuplicates() throws Exception {
		Cookie admin = admin();
		MockMultipartFile file = tsv("# 관리자 메모", HEADER, row("r-1", "첫 줄\\n둘째 줄", "5", "건성", "2026-11-01"),
				row("r-2", "본문 둘", "", "", ""));

		upload(admin, file, true).andExpect(status().isOk())
			.andExpect(jsonPath("$.saved").value(true))
			.andExpect(jsonPath("$.totalRows").value(2))
			.andExpect(jsonPath("$.newReviews").value(2))
			.andExpect(jsonPath("$.duplicates").value(0))
			.andExpect(jsonPath("$.errorCount").value(0));

		long sourceId = jdbc.queryForObject("SELECT id FROM data_sources WHERE name = ?", Long.class, sourceName);
		assertThat(jdbc.queryForObject("SELECT source_type FROM data_sources WHERE id = ?", String.class, sourceId))
			.isEqualTo("FILE");
		assertThat(jdbc.queryForObject("SELECT usage_terms FROM data_sources WHERE id = ?", String.class, sourceId))
			.isEqualTo("내부 분석용으로만 사용");
		assertThat(jdbc.queryForList(
				"SELECT analysis_status FROM reviews WHERE data_source_id = ? AND product_id = ?", String.class, sourceId,
				productId)).containsExactly("PENDING", "PENDING");
		assertThat(jdbc.queryForObject("SELECT content FROM reviews WHERE data_source_id = ? AND external_id = 'r-1'",
				String.class, sourceId)).isEqualTo("첫 줄\n둘째 줄");

		// 다시 올리면(이용 조건 생략: 기존 값 유지) 모두 이미 등록된 리뷰
		upload(admin, file, false).andExpect(jsonPath("$.saved").value(true))
			.andExpect(jsonPath("$.newReviews").value(0))
			.andExpect(jsonPath("$.duplicates").value(2));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM reviews WHERE data_source_id = ?", Integer.class, sourceId))
			.isEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT usage_terms FROM data_sources WHERE id = ?", String.class, sourceId))
			.isEqualTo("내부 분석용으로만 사용");
	}

	@Test
	@DisplayName("한 행이라도 틀리면(형식 오류, 없는 상품) 아무것도 저장하지 않고 행별 오류를 돌려준다")
	void rejectsWholeFileOnError() throws Exception {
		MockMultipartFile file = tsv(HEADER, row("r-1", "정상 행", "", "", ""), row("r-2", "평점 오류", "9", "", ""),
				brand + "\t없는 상품\tr-3\t본문\t\t\t");

		upload(admin(), file, true).andExpect(status().isOk())
			.andExpect(jsonPath("$.saved").value(false))
			.andExpect(jsonPath("$.totalRows").value(3))
			.andExpect(jsonPath("$.errorCount").value(2))
			.andExpect(jsonPath("$.errors[0].lineNo").value(3))
			.andExpect(jsonPath("$.errors[0].column").value("rating"))
			.andExpect(jsonPath("$.errors[1].lineNo").value(4))
			.andExpect(jsonPath("$.errors[1].column").value("product"));

		assertThat(jdbc.queryForObject("SELECT count(*) FROM reviews WHERE product_id = ?", Integer.class, productId))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM data_sources WHERE name = ?", Integer.class, sourceName))
			.isZero();
	}

	@Test
	@DisplayName("dryRun은 검사 결과만 돌려주고 저장하지 않는다")
	void dryRun() throws Exception {
		mockMvc
			.perform(multipart(IMPORT_PATH).file(tsv(HEADER, row("r-1", "본문", "", "", "")))
				.param("sourceName", sourceName)
				.param("usageTerms", "내부 분석용으로만 사용")
				.param("dryRun", "true")
				.header("X-Requested-With", "fetch")
				.cookie(admin()))
			.andExpect(jsonPath("$.saved").value(false))
			.andExpect(jsonPath("$.dryRun").value(true))
			.andExpect(jsonPath("$.newReviews").value(1));

		assertThat(jdbc.queryForObject("SELECT count(*) FROM reviews WHERE product_id = ?", Integer.class, productId))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM data_sources WHERE name = ?", Integer.class, sourceName))
			.isZero();
	}

	@Test
	@DisplayName("새 출처는 이용 조건이 필수, UTF-8이 아닌 파일·파일 누락은 400")
	void inputErrors() throws Exception {
		Cookie admin = admin();
		upload(admin, tsv(HEADER, row("r-1", "본문", "", "", "")), false).andExpect(jsonPath("$.saved").value(false))
			.andExpect(jsonPath("$.errors[0].column").value("usageTerms"));

		MockMultipartFile cp949 = new MockMultipartFile("file", "reviews.tsv", "text/tab-separated-values",
				(HEADER + "\n" + row("r-1", "한글 본문", "", "", "")).getBytes(Charset.forName("MS949")));
		upload(admin, cp949, true).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_REVIEW_FILE"))
			.andExpect(jsonPath("$.fieldErrors[0].field").value("file"));

		mockMvc
			.perform(multipart(IMPORT_PATH).param("sourceName", sourceName)
				.header("X-Requested-With", "fetch")
				.cookie(admin))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("file"));

		mockMvc
			.perform(multipart(IMPORT_PATH).file(tsv(HEADER, row("r-1", "본문", "", "", "")))
				.header("X-Requested-With", "fetch")
				.cookie(admin))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("sourceName"));
	}

	@Test
	@DisplayName("리뷰 목록: 비회원도 볼 수 있고, 최신순(작성일 없는 리뷰는 뒤)·출처 표시·피부 타입 필터·페이지")
	void listsReviews() throws Exception {
		upload(admin(), tsv(HEADER, row("old", "오래된 리뷰", "3", "DRY", "2026-01-01"),
				row("new", "최근 리뷰", "5", "OILY", "2026-11-20"), row("nodate", "작성일 없음", "", "", "")), true)
			.andExpect(jsonPath("$.saved").value(true));
		String path = "/api/products/" + productId + "/reviews";

		mockMvc.perform(get(path))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(3))
			.andExpect(jsonPath("$.items[0].content").value("최근 리뷰"))
			.andExpect(jsonPath("$.items[0].rating").value(5))
			.andExpect(jsonPath("$.items[0].skinType.code").value("OILY"))
			.andExpect(jsonPath("$.items[0].skinType.name").value("지성"))
			.andExpect(jsonPath("$.items[0].source.name").value(sourceName))
			.andExpect(jsonPath("$.items[1].content").value("오래된 리뷰"))
			.andExpect(jsonPath("$.items[2].content").value("작성일 없음"))
			.andExpect(jsonPath("$.items[2].writtenAt").doesNotExist())
			.andExpect(jsonPath("$.hasNext").value(false));

		mockMvc.perform(get(path).param("skinType", "DRY"))
			.andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.items[0].content").value("오래된 리뷰"));
		mockMvc.perform(get(path).param("size", "2"))
			.andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.hasNext").value(true));
		mockMvc.perform(get(path).param("skinType", "SUPER")).andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("숨김 상품·없는 상품의 리뷰 목록은 404")
	void hiddenProduct() throws Exception {
		long hidden = product("숨김브랜드-" + UUID.randomUUID(), "숨김상품", "HIDDEN");
		mockMvc.perform(get("/api/products/" + hidden + "/reviews")).andExpect(status().isNotFound());
		mockMvc.perform(get("/api/products/999999999/reviews")).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("리뷰 분석 응답 검사기의 피부 고민 코드가 DB의 피부 고민과 같다")
	void concernCodesMatchDatabase() {
		assertThat(jdbc.queryForList("SELECT code FROM skin_concerns", String.class))
			.containsExactlyInAnyOrderElementsOf(ReviewResponseValidator.CONCERN_CODES);
	}

	// --- helpers ---

	private ResultActions upload(Cookie admin, MockMultipartFile file, boolean withTerms) throws Exception {
		var request = multipart(IMPORT_PATH).file(file)
			.param("sourceName", sourceName)
			.param("sourceUrl", "https://example.com/reviews")
			.header("X-Requested-With", "fetch")
			.cookie(admin);
		if (withTerms) {
			request.param("usageTerms", "내부 분석용으로만 사용");
		}
		return mockMvc.perform(request);
	}

	private String row(String externalId, String content, String rating, String skinType, String writtenAt) {
		return String.join("\t", brand, productName, externalId, content, rating, skinType, writtenAt);
	}

	private static MockMultipartFile tsv(String... lines) {
		return new MockMultipartFile("file", "reviews.tsv", "text/tab-separated-values",
				String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
	}

	private long product(String brandName, String name, String status) {
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "상품출처-" + UUID.randomUUID());
		long brandId = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class, brandName);
		return jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status, status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories LIMIT 1), ?, ?, 20000, 'COMPLETE', ?, current_date, now(), now())
				RETURNING id
				""", Long.class, brandId, source, name, status);
	}

	private Cookie member() throws Exception {
		String email = "review-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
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
		String email = "review-admin-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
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
