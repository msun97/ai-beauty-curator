package com.aibeauty.api.trend.snapshot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.VerifiedEmails;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;
import com.aibeauty.api.trend.collection.TrendCollectionService;

import jakarta.servlet.http.Cookie;

/** 북마크·비교 담기·공유가 트렌드용 행동으로 남는지 (FR-TRD-03, FR-SHR-02, NFR-PRIV-04) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductActionIntegrationTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	TrendInputLoader inputLoader;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("새로 북마크·비교 담기·공유하면 actor_key로 남고, 해제·빼기는 남지 않으며, 같은 날 되풀이해도 1건")
	void recordsOncePerDay() throws Exception {
		long product = product();
		Cookie member = member();

		for (int i = 0; i < 2; i++) {
			mockMvc.perform(withCsrf(put("/api/users/me/bookmarks/" + product), member)).andExpect(status().isOk());
			mockMvc.perform(withCsrf(delete("/api/users/me/bookmarks/" + product), member))
				.andExpect(status().isNoContent());
			mockMvc.perform(withCsrf(put("/api/users/me/compare-items/" + product), member)).andExpect(status().isOk());
			mockMvc.perform(withCsrf(delete("/api/users/me/compare-items/" + product), member))
				.andExpect(status().isNoContent());
			mockMvc.perform(withCsrf(post("/api/products/" + product + "/share"), member))
				.andExpect(status().isNoContent());
		}

		assertThat(actions(product)).containsExactly("BOOKMARK", "COMPARE", "SHARE");
		assertThat(jdbc.queryForList("SELECT DISTINCT actor_key::text FROM product_actions WHERE product_id = ?",
				String.class, product)).containsExactly(actorKey(member));
	}

	@Test
	@DisplayName("비회원 목록을 옮겨 담은 상품도 비교 행동으로 남고, 이미 담겨 있던 상품은 남지 않는다")
	void mergeRecordsNewItemsOnly() throws Exception {
		long kept = product();
		long moved = product();
		Cookie member = member();
		mockMvc.perform(withCsrf(put("/api/users/me/compare-items/" + kept), member)).andExpect(status().isOk());
		jdbc.update("DELETE FROM product_actions WHERE product_id = ?", kept);

		mockMvc.perform(withCsrf(post("/api/users/me/compare-items/merge"), member).contentType(MediaType.APPLICATION_JSON)
			.content("{\"productIds\":[" + kept + "," + moved + "]}")).andExpect(status().isOk());

		assertThat(actions(kept)).isEmpty();
		assertThat(actions(moved)).containsExactly("COMPARE");
	}

	@Test
	@DisplayName("남긴 행동은 이번 주 트렌드 서비스 신호에 사람 수로 잡힌다")
	void countedInTrendServiceSignal() throws Exception {
		long product = product();
		for (int i = 0; i < 2; i++) {
			Cookie member = member();
			mockMvc.perform(withCsrf(put("/api/users/me/bookmarks/" + product), member)).andExpect(status().isOk());
			mockMvc.perform(withCsrf(post("/api/products/" + product + "/share"), member))
				.andExpect(status().isNoContent());
		}
		LocalDate thisWeek = LocalDate.now(TrendCollectionService.ZONE)
			.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

		TrendCalculator.Signal signal = inputLoader.service(TrendTarget.PRODUCT, thisWeek, 4).get(product);
		// 2명 x (북마크, 공유)
		assertThat(signal.recent()).isEqualByComparingTo(BigDecimal.valueOf(4));
	}

	@Test
	@DisplayName("공유: 없거나 숨긴 상품은 404, 비회원은 401, CSRF 헤더 없으면 403")
	void shareValidation() throws Exception {
		long hidden = product();
		jdbc.update("UPDATE products SET status = 'HIDDEN' WHERE id = ?", hidden);
		Cookie member = member();

		mockMvc.perform(withCsrf(post("/api/products/" + hidden + "/share"), member))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		mockMvc.perform(withCsrf(post("/api/products/" + Long.MAX_VALUE + "/share"), member))
			.andExpect(status().isNotFound());
		mockMvc.perform(post("/api/products/" + product() + "/share").header("X-Requested-With", "fetch"))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/products/" + product() + "/share").cookie(member)).andExpect(status().isForbidden());
		assertThat(actions(hidden)).isEmpty();
	}

	// --- 도움 함수 ---------------------------------------------------------------

	List<String> actions(long productId) {
		return jdbc.queryForList("SELECT action_type FROM product_actions WHERE product_id = ? ORDER BY action_type",
				String.class, productId);
	}

	String actorKey(Cookie member) {
		return jdbc.queryForObject("SELECT actor_key::text FROM users WHERE email = ?", String.class, emails.get(member));
	}

	final java.util.Map<Cookie, String> emails = new java.util.HashMap<>();

	Cookie member() throws Exception {
		String email = "act-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
		Cookie cookie = mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getCookie(AuthCookies.ACCESS_TOKEN);
		emails.put(cookie, email);
		return cookie;
	}

	static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder, Cookie member) {
		return builder.header("X-Requested-With", "fetch").cookie(member);
	}

	long product() {
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "출처-" + UUID.randomUUID());
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"브랜드-" + UUID.randomUUID());
		return jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories WHERE code = 'SERUM'), ?, ?, 20000, 'COMPLETE', current_date, now(), now())
				RETURNING id
				""", Long.class, brand, source, "행동-" + UUID.randomUUID());
	}
}
