package com.aibeauty.api.review;

import static com.aibeauty.api.AdminAccounts.withCsrf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.aibeauty.api.AdminAccounts;
import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.review.application.ReviewAnalysisStore;

import jakarta.servlet.http.Cookie;

/** 관리자 리뷰 목록·숨김 (FR-ADM-05) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReviewAdminIntegrationTest {

	private static final String PATH = "/api/admin/reviews";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	ReviewAnalysisStore store;

	@MockitoBean
	AuthMailSender mailSender;

	AdminAccounts accounts;
	long productId;
	long visibleId;
	long targetId;

	@BeforeEach
	void setUp() {
		accounts = new AdminAccounts(mockMvc, jdbc);
		String suffix = UUID.randomUUID().toString().substring(0, 8);
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "리뷰관리출처-" + suffix);
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class, "리뷰관리브랜드" + suffix);
		productId = jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, ingredient_status, status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories LIMIT 1), ?, ?, 'COMPLETE', 'ACTIVE', current_date, now(), now())
				RETURNING id
				""", Long.class, brand, source, "리뷰관리상품" + suffix);
		visibleId = review(source, "a" + suffix, "촉촉하고 좋아요");
		targetId = review(source, "b" + suffix, "광고성 리뷰 " + suffix);
	}

	@Test
	@DisplayName("관리자가 아니면 403")
	void adminOnly() throws Exception {
		Cookie member = accounts.member();
		mockMvc.perform(get(PATH).cookie(member)).andExpect(status().isForbidden());
		mockMvc.perform(withCsrf(patch(PATH + "/" + targetId + "/visibility"), member)
				.contentType(MediaType.APPLICATION_JSON).content("{\"hidden\": true}"))
			.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("숨긴 리뷰는 공개 목록과 분석 대기에서 빠지고, 관리자 목록에는 숨김으로 남으며 되돌릴 수 있다")
	void hideAndRestore() throws Exception {
		Cookie admin = accounts.admin();
		mockMvc.perform(get(PATH).cookie(admin).param("productId", String.valueOf(productId)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.items[0].id").value(targetId))
			.andExpect(jsonPath("$.items[0].hidden").value(false))
			.andExpect(jsonPath("$.items[0].rating").value(5));

		mockMvc.perform(withCsrf(patch(PATH + "/" + targetId + "/visibility"), admin)
				.contentType(MediaType.APPLICATION_JSON).content("{\"hidden\": true}"))
			.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/products/" + productId + "/reviews"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.items[0].id").value(visibleId));
		assertThat(store.findPending(10_000)).extracting(ReviewAnalysisStore.PendingReview::id)
			.contains(visibleId).doesNotContain(targetId);
		mockMvc.perform(get(PATH).cookie(admin).param("productId", String.valueOf(productId)).param("hidden", "true"))
			.andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.items[0].hidden").value(true));

		mockMvc.perform(withCsrf(patch(PATH + "/" + targetId + "/visibility"), admin)
				.contentType(MediaType.APPLICATION_JSON).content("{\"hidden\": false}"))
			.andExpect(status().isNoContent());
		mockMvc.perform(get("/api/products/" + productId + "/reviews"))
			.andExpect(jsonPath("$.items.length()").value(2));
	}

	@Test
	@DisplayName("내용으로 검색하고, 없는 리뷰는 404")
	void searchAndNotFound() throws Exception {
		Cookie admin = accounts.admin();
		mockMvc.perform(get(PATH).cookie(admin).param("query", "광고성 리뷰"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[?(@.id == " + targetId + ")]").exists());
		mockMvc.perform(withCsrf(patch(PATH + "/999999999/visibility"), admin)
				.contentType(MediaType.APPLICATION_JSON).content("{\"hidden\": true}"))
			.andExpect(status().isNotFound());
	}

	long review(long source, String externalId, String content) {
		return jdbc.queryForObject("""
				INSERT INTO reviews (product_id, data_source_id, external_id, content, rating, written_at, analysis_status, created_at)
				VALUES (?, ?, ?, ?, 5, current_date, 'PENDING', now())
				RETURNING id
				""", Long.class, productId, source, externalId, content);
	}
}
