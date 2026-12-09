package com.aibeauty.api.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.hamcrest.Matchers;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.VerifiedEmails;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;

import jakarta.servlet.http.Cookie;

/** 피부 프로필 저장·조회 (FR-PRF-01, 04, 06) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SkinProfileIntegrationTest {

	private static final String PATH = "/api/users/me/skin-profile";

	private static final String FULL = """
			{"skinType":"COMBINATION","sensitive":true,"concerns":["PORE","DRYNESS"],
			 "budgetMin":10000,"budgetMax":30000,"interestCategories":["SERUM","TONER"]}
			""";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("처음엔 404 SKIN_PROFILE_NOT_FOUND, 저장하면 코드·이름과 함께 표시 순서대로 돌려준다")
	void createAndGet() throws Exception {
		Cookie access = signup(newEmail());
		mockMvc.perform(get(PATH).cookie(access))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("SKIN_PROFILE_NOT_FOUND"));

		save(access, FULL).andExpect(status().isOk())
			.andExpect(jsonPath("$.skinType.code").value("COMBINATION"))
			.andExpect(jsonPath("$.skinType.name").value("복합성"))
			.andExpect(jsonPath("$.sensitive").value(true))
			// 보낸 순서가 아니라 화면 표시 순서(display_order)
			.andExpect(jsonPath("$.concerns[*].code").value(Matchers.contains("DRYNESS", "PORE")))
			.andExpect(jsonPath("$.concerns[*].name").value(Matchers.contains("건조", "모공")))
			.andExpect(jsonPath("$.budgetMin").value(10000))
			.andExpect(jsonPath("$.budgetMax").value(30000))
			.andExpect(jsonPath("$.interestCategories[*].code").value(Matchers.contains("TONER", "SERUM")))
			.andExpect(jsonPath("$.updatedAt").isNotEmpty());

		mockMvc.perform(get(PATH).cookie(access))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.concerns", Matchers.hasSize(2)));
	}

	@Test
	@DisplayName("수정은 전체 교체: 고민·카테고리 목록이 바뀌고, 보내지 않은 항목은 비워진다")
	void updateReplaces() throws Exception {
		String email = newEmail();
		Cookie access = signup(email);
		save(access, FULL).andExpect(status().isOk());

		save(access, "{\"skinType\":\"DRY\",\"sensitive\":false,\"concerns\":[\"REDNESS\"]}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.skinType.code").value("DRY"))
			.andExpect(jsonPath("$.sensitive").value(false))
			.andExpect(jsonPath("$.concerns[*].code").value(Matchers.contains("REDNESS")))
			.andExpect(jsonPath("$.budgetMin").doesNotExist())
			.andExpect(jsonPath("$.interestCategories", Matchers.hasSize(0)));

		long userId = userId(email);
		assertThat(count("user_skin_profiles", userId)).isOne();
		assertThat(count("user_skin_concerns", userId)).isOne();
		assertThat(count("user_interest_categories", userId)).isZero();
	}

	@Test
	@DisplayName("피부 타입과 민감성만 있으면 저장된다 (나머지는 선택)")
	void minimal() throws Exception {
		Cookie access = signup(newEmail());
		save(access, "{\"skinType\":\"NORMAL\",\"sensitive\":false}").andExpect(status().isOk())
			.andExpect(jsonPath("$.concerns", Matchers.hasSize(0)))
			.andExpect(jsonPath("$.budgetMax").doesNotExist());
	}

	@Test
	@DisplayName("입력 검증: 필수값 누락, 고민 4개·중복·없는 코드, 없는 카테고리, 예산 음수·상한 초과·역전")
	void validation() throws Exception {
		Cookie access = signup(newEmail());
		expectField(save(access, "{\"sensitive\":true}"), "skinType");
		expectField(save(access, "{\"skinType\":\"DRY\"}"), "sensitive");
		expectField(save(access, "{\"skinType\":\"DRY\",\"sensitive\":true,"
				+ "\"concerns\":[\"DRYNESS\",\"PORE\",\"REDNESS\",\"TROUBLE\"]}"), "concerns")
			.andExpect(jsonPath("$.fieldErrors[0].message").value("피부 고민은 최대 3개까지 고를 수 있어요."));
		expectField(save(access, "{\"skinType\":\"DRY\",\"sensitive\":true,\"concerns\":[\"PORE\",\"PORE\"]}"),
				"concerns")
			.andExpect(jsonPath("$.code").value("INVALID_CONCERN"));
		expectField(save(access, "{\"skinType\":\"DRY\",\"sensitive\":true,\"concerns\":[\"WRINKLE\"]}"), "concerns")
			.andExpect(jsonPath("$.code").value("INVALID_CONCERN"));
		expectField(save(access, "{\"skinType\":\"DRY\",\"sensitive\":true,\"interestCategories\":[\"LIPSTICK\"]}"),
				"interestCategories")
			.andExpect(jsonPath("$.code").value("INVALID_CATEGORY"));
		expectField(save(access, "{\"skinType\":\"DRY\",\"sensitive\":true,\"budgetMin\":-1}"), "budgetMin");
		expectField(save(access, "{\"skinType\":\"DRY\",\"sensitive\":true,\"budgetMax\":1000001}"), "budgetMax");
		expectField(save(access, "{\"skinType\":\"DRY\",\"sensitive\":true,\"budgetMin\":30000,\"budgetMax\":10000}"),
				"budgetMax")
			.andExpect(jsonPath("$.code").value("INVALID_BUDGET_RANGE"));
		save(access, "{\"skinType\":\"OILYDRY\",\"sensitive\":true}").andExpect(status().isBadRequest());

		// 실패한 요청은 아무것도 저장하지 않는다
		mockMvc.perform(get(PATH).cookie(access)).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("동의 철회 상태면 SKIN_DATA_CONSENT_REQUIRED, 철회하면 저장된 프로필도 지워진다")
	void requiresSkinDataConsent() throws Exception {
		Cookie access = signup(newEmail());
		save(access, FULL).andExpect(status().isOk());

		mockMvc.perform(withCsrf(delete("/api/users/me/consents/skin-data"), access)).andExpect(status().isOk());
		mockMvc.perform(get(PATH).cookie(access)).andExpect(status().isNotFound());
		save(access, FULL).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("SKIN_DATA_CONSENT_REQUIRED"));

		mockMvc.perform(withCsrf(put("/api/users/me/consents/skin-data"), access)).andExpect(status().isOk());
		save(access, FULL).andExpect(status().isOk());
	}

	@Test
	@DisplayName("로그인하지 않았거나 CSRF 헤더 없이 저장하면 거절")
	void requiresLoginAndCsrfHeader() throws Exception {
		mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
		Cookie access = signup(newEmail());
		mockMvc.perform(put(PATH).cookie(access).contentType(MediaType.APPLICATION_JSON).content(FULL))
			.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("내 프로필 저장은 다른 회원의 프로필에 영향을 주지 않는다")
	void isolatedPerUser() throws Exception {
		Cookie alice = signup(newEmail());
		Cookie bob = signup(newEmail());
		save(alice, FULL).andExpect(status().isOk());
		save(bob, "{\"skinType\":\"OILY\",\"sensitive\":false,\"concerns\":[\"OILINESS\"]}").andExpect(status().isOk());

		mockMvc.perform(get(PATH).cookie(alice))
			.andExpect(jsonPath("$.skinType.code").value("COMBINATION"))
			.andExpect(jsonPath("$.concerns[*].code").value(Matchers.contains("DRYNESS", "PORE")));
	}

	@Test
	@DisplayName("같은 회원이 동시에 서로 다른 프로필을 저장해도 목록이 섞이지 않는다 (마지막 저장 하나로 일관)")
	void concurrentSavesStayConsistent() throws Exception {
		String email = newEmail();
		Cookie access = signup(email);
		List<String> bodies = List.of(
				"{\"skinType\":\"DRY\",\"sensitive\":true,\"concerns\":[\"DRYNESS\",\"DEAD_SKIN\"]}",
				"{\"skinType\":\"OILY\",\"sensitive\":false,\"concerns\":[\"OILINESS\",\"PORE\",\"TROUBLE\"]}");

		ExecutorService pool = Executors.newFixedThreadPool(8);
		CountDownLatch start = new CountDownLatch(1);
		List<Future<Integer>> results = new ArrayList<>();
		try {
			for (int i = 0; i < 8; i++) {
				String body = bodies.get(i % 2);
				results.add(pool.submit(() -> {
					start.await();
					return save(access, body).andReturn().getResponse().getStatus();
				}));
			}
			start.countDown();
			for (Future<Integer> result : results) assertThat(result.get()).isEqualTo(200);
		}
		finally {
			pool.shutdownNow();
		}

		long userId = userId(email);
		String type = jdbc.queryForObject("SELECT skin_type FROM user_skin_profiles WHERE user_id = ?", String.class,
				userId);
		List<String> concerns = jdbc.queryForList("""
				SELECT c.code FROM user_skin_concerns u JOIN skin_concerns c ON c.id = u.concern_id
				WHERE u.user_id = ? ORDER BY c.code
				""", String.class, userId);
		if (type.equals("DRY")) assertThat(concerns).containsExactly("DEAD_SKIN", "DRYNESS");
		else assertThat(concerns).containsExactly("OILINESS", "PORE", "TROUBLE");
	}

	private ResultActions expectField(ResultActions actions, String field) throws Exception {
		return actions.andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value(field));
	}

	private ResultActions save(Cookie access, String body) throws Exception {
		return mockMvc.perform(withCsrf(put(PATH), access).contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder, Cookie access) {
		return builder.header("X-Requested-With", "fetch").cookie(access);
	}

	private int count(String table, long userId) {
		return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE user_id = ?", Integer.class, userId);
	}

	private long userId(String email) {
		return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
	}

	private Cookie signup(String email) throws Exception {
		return mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getCookie(AuthCookies.ACCESS_TOKEN);
	}

	private static String newEmail() {
		return "profile-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
	}
}
