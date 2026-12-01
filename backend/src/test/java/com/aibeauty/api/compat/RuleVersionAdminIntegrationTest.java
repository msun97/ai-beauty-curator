package com.aibeauty.api.compat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.VerifiedEmails;
import com.aibeauty.api.compat.application.RecommendationReplayer;
import com.aibeauty.api.compat.application.RecommendationStore;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/**
 * 궁합 점수 규칙 버전 관리 (FR-ADM-08, FR-REC-07).
 * 활성 버전은 모든 테스트가 함께 쓰므로, 테스트가 끝나면 v1.0을 다시 활성으로 돌려 놓는다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RuleVersionAdminIntegrationTest {

	private static final String PATH = "/api/admin/rule-versions";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	RecommendationStore store;

	@Autowired
	RecommendationReplayer replayer;

	@MockitoBean
	AuthMailSender mailSender;

	@AfterEach
	void restoreV1() {
		jdbc.update("UPDATE rule_versions SET is_active = false WHERE is_active AND version <> 'v1.0'");
		jdbc.update("UPDATE rule_versions SET is_active = true WHERE version = 'v1.0' AND NOT is_active");
	}

	@Test
	@DisplayName("관리자가 아니면 403, 비로그인은 401")
	void adminOnly() throws Exception {
		Cookie member = signup().member();
		mockMvc.perform(get(PATH).cookie(member)).andExpect(status().isForbidden());
		mockMvc.perform(withCsrf(post(PATH), member).contentType(MediaType.APPLICATION_JSON).content(body(newVersion(), 35)))
			.andExpect(status().isForbidden());
		mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("새 버전은 비활성으로 만들어지고, 직전 버전 대비 바뀐 값과 만든 관리자를 보여준다")
	void createShowsChanges() throws Exception {
		Account admin = admin();
		String version = newVersion();

		String created = mockMvc
			.perform(withCsrf(post(PATH), admin.cookie()).contentType(MediaType.APPLICATION_JSON).content(body(version, 40)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.version").value(version))
			.andExpect(jsonPath("$.active").value(false))
			.andExpect(jsonPath("$.weights.concern").value(40.0))
			.andExpect(jsonPath("$.createdBy").value(admin.id()))
			.andExpect(jsonPath("$.recommendationCount").value(0))
			.andExpect(jsonPath("$.changeNote").value("피부 고민 비중을 높임"))
			.andReturn().getResponse().getContentAsString();
		long first = ((Number) JsonPath.read(created, "$.id")).longValue();

		// 바로 다음 버전: concern 40 → 45, skinType 20 → 15만 바뀐다
		String next = newVersion();
		String second = mockMvc
			.perform(withCsrf(post(PATH), admin.cookie()).contentType(MediaType.APPLICATION_JSON).content(body(next, 45)))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(second, "$.id")).longValue();
		mockMvc.perform(get(PATH + "/" + id).cookie(admin.cookie()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.previousVersion").value(version))
			.andExpect(jsonPath("$.changes", Matchers.hasSize(2)))
			.andExpect(jsonPath("$.changes[0].key").value("weights.concern"))
			.andExpect(jsonPath("$.changes[0].before").value(40.0))
			.andExpect(jsonPath("$.changes[0].after").value(45.0))
			.andExpect(jsonPath("$.changes[1].key").value("weights.skinType"))
			.andExpect(jsonPath("$.changes[1].after").value(15.0));

		mockMvc.perform(get(PATH).cookie(admin.cookie()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].id").value(id))
			.andExpect(jsonPath("$.items[1].id").value(first))
			.andExpect(jsonPath("$.items[?(@.version == 'v1.0')].active").value(Matchers.contains(true)));
	}

	@Test
	@DisplayName("가중치 합이 100이 아니거나 범위·형식이 틀리면 400, 같은 이름은 409")
	void validation() throws Exception {
		Cookie admin = admin().cookie();
		mockMvc.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON).content(body(newVersion(), 50)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_RULE_WEIGHTS"))
			.andExpect(jsonPath("$.fieldErrors[0].field").value("weights"))
			.andExpect(jsonPath("$.fieldErrors[0].message").value("가중치의 합이 100이어야 해요. (지금 115)"));
		mockMvc.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON)
			.content(body(newVersion(), 35).replace("\"good\": 70", "\"good\": 170")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("thresholds.good"));
		mockMvc.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON).content(body("1.1", 35)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("version"));
		mockMvc.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON)
			.content(body(newVersion(), 35).replace("피부 고민 비중을 높임", " ")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.fieldErrors[0].field").value("changeNote"));
		mockMvc.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON).content(body("v1.0", 35)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("RULE_VERSION_DUPLICATE"));
		mockMvc.perform(withCsrf(post(PATH + "/999999/activate"), admin)).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("활성화하면 새 추천은 새 버전으로 계산되고, 이전 추천은 ruleChanged가 되며 옛 버전으로 그대로 재현된다")
	void activateSwitchesNewRecommendations() throws Exception {
		Cookie admin = admin().cookie();
		Account member = signup();
		saveProfile(member.cookie());
		String before = mockMvc.perform(withCsrf(post("/api/users/me/recommendations"), member.cookie()))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.ruleVersion").value("v1.0"))
			.andExpect(jsonPath("$.ruleChanged").value(false))
			.andReturn().getResponse().getContentAsString();
		long oldRecommendation = ((Number) JsonPath.read(before, "$.id")).longValue();

		String version = newVersion();
		String created = mockMvc
			.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON).content(body(version, 40)))
			.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(created, "$.id")).longValue();
		mockMvc.perform(withCsrf(post(PATH + "/" + id + "/activate"), admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.active").value(true));
		mockMvc.perform(withCsrf(post(PATH + "/" + id + "/activate"), admin)).andExpect(jsonPath("$.active").value(true));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM rule_versions WHERE is_active", Long.class)).isEqualTo(1);

		mockMvc.perform(get("/api/users/me/recommendations/latest").cookie(member.cookie()))
			.andExpect(jsonPath("$.id").value(oldRecommendation))
			.andExpect(jsonPath("$.ruleVersion").value("v1.0"))
			.andExpect(jsonPath("$.ruleChanged").value(true));
		assertThat(replayer.replay(store.find(member.id(), oldRecommendation).orElseThrow()).reproducible()).isTrue();

		mockMvc.perform(withCsrf(post("/api/users/me/recommendations"), member.cookie()))
			.andExpect(jsonPath("$.ruleVersion").value(version))
			.andExpect(jsonPath("$.ruleChanged").value(false));
		mockMvc.perform(get(PATH + "/" + id).cookie(admin)).andExpect(jsonPath("$.recommendationCount").value(1));
	}

	@Test
	@DisplayName("항목이 다른 버전이 섞여 있어도 목록·상세가 열리고, 한쪽에만 있는 항목은 바뀐 값으로 보여준다")
	void readsVersionsWithDifferentKeys() throws Exception {
		Cookie admin = admin().cookie();
		long legacy = jdbc.queryForObject("""
				INSERT INTO rule_versions (version, weights, thresholds, created_at)
				VALUES (?, '{"concern": 35, "legacyOnly": 5}', '{}', now()) RETURNING id
				""", Long.class, newVersion());
		String created = mockMvc
			.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON).content(body(newVersion(), 35)))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(created, "$.id")).longValue();

		mockMvc.perform(get(PATH).cookie(admin)).andExpect(status().isOk());
		mockMvc.perform(get(PATH + "/" + legacy).cookie(admin))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.weights.legacyOnly").value(5));
		mockMvc.perform(get(PATH + "/" + id).cookie(admin))
			.andExpect(jsonPath("$.changes[?(@.key == 'weights.concern')]").isEmpty())
			.andExpect(jsonPath("$.changes[?(@.key == 'weights.skinType')].before").value(Matchers.contains((Object) null)))
			.andExpect(jsonPath("$.changes[?(@.key == 'weights.legacyOnly')].after").value(Matchers.contains((Object) null)));
	}

	@Test
	@DisplayName("DB가 버전 내용 수정을 거부하고, 활성 여부만 바꿀 수 있다")
	void versionsAreImmutable() {
		assertThatThrownBy(() -> jdbc.update("UPDATE rule_versions SET weights = '{}' WHERE version = 'v1.0'"))
			.isInstanceOf(DataAccessException.class)
			.hasMessageContaining("고칠 수 없습니다");
		assertThatThrownBy(() -> jdbc.update("UPDATE rule_versions SET change_note = '몰래 수정' WHERE version = 'v1.0'"))
			.isInstanceOf(DataAccessException.class);
		jdbc.update("UPDATE rule_versions SET is_active = true WHERE version = 'v1.0'");
	}

	// --- 도움 함수 ---------------------------------------------------------------

	record Account(long id, Cookie cookie, String email) {
		Cookie member() {
			return cookie;
		}
	}

	Account signup() throws Exception {
		String email = "rule-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
		Cookie access = mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getCookie(AuthCookies.ACCESS_TOKEN);
		long id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
		return new Account(id, access, email);
	}

	/** 가입 후 DB에서 ADMIN으로 바꾸고 다시 로그인해 역할이 담긴 토큰을 받는다 (docs/scoring.md 9장) */
	Account admin() throws Exception {
		Account account = signup();
		jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", account.id());
		Cookie access = mockMvc
			.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content("{\"email\":\"" + account.email() + "\",\"password\":\"password123\"}"))
			.andExpect(status().isOk())
			.andReturn().getResponse().getCookie(AuthCookies.ACCESS_TOKEN);
		return new Account(account.id(), access, account.email());
	}

	void saveProfile(Cookie member) throws Exception {
		mockMvc.perform(withCsrf(put("/api/users/me/skin-profile"), member).contentType(MediaType.APPLICATION_JSON)
			.content("{\"skinType\":\"NORMAL\",\"sensitive\":false,\"concerns\":[\"DULLNESS\"]}"))
			.andExpect(status().isOk());
	}

	static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder, Cookie cookie) {
		return builder.header("X-Requested-With", "fetch").cookie(cookie);
	}

	static final AtomicInteger SEQUENCE = new AtomicInteger(100);

	/** 이 테스트에서만 쓰는 버전 이름 (v9.100, v9.101, …) */
	static String newVersion() {
		return "v9." + SEQUENCE.getAndIncrement();
	}

	/** v1.0에서 concern만 바꾸고 skinType으로 합을 맞춘다 (concern 35면 v1.0과 같음, 50이면 합 115) */
	static String body(String version, int concern) {
		int skinType = concern == 50 ? 25 : 60 - concern;
		return """
				{"version": "%s",
				 "weights": {"concern": %d, "skinType": %d, "preferred": 20, "price": 10, "review": 10},
				 "thresholds": {"good": 70, "minAvailableWeight": 40, "preferredOne": 70, "priceTolerance": 0.2,
				                "priceNear": 50, "reviewMinSamples": 10, "reviewSmallSampleFactor": 0.5},
				 "changeNote": "피부 고민 비중을 높임"}
				""".formatted(version, concern, skinType);
	}
}
