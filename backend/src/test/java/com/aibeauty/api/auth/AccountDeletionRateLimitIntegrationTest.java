package com.aibeauty.api.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;

import jakarta.servlet.http.Cookie;

/** 회원 탈퇴 비밀번호 확인 횟수 제한 (FIX-012). 이 테스트에서는 사용자당 2회로 낮춘다 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.rate-limit.rules.withdrawal-user.limit=2")
class AccountDeletionRateLimitIntegrationTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("비밀번호를 2번 틀리면 3번째는 맞는 비밀번호여도 429, 계정은 남는다")
	void limitsPasswordGuessing() throws Exception {
		String email = "bye-limit-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
		Cookie access = mockMvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
			.header("X-Requested-With", "fetch")
			.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getCookie(AuthCookies.ACCESS_TOKEN);

		withdraw(access, "wrong12345").andExpect(status().isBadRequest());
		withdraw(access, "wrong67890").andExpect(status().isBadRequest());
		withdraw(access, "password123").andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"))
			.andExpect(header().exists("Retry-After"));

		org.assertj.core.api.Assertions
			.assertThat(jdbc.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class, email))
			.isOne();
	}

	private ResultActions withdraw(Cookie access, String password) throws Exception {
		return mockMvc.perform(post("/api/users/me/withdrawal").contentType(MediaType.APPLICATION_JSON)
			.header("X-Requested-With", "fetch")
			.cookie(access)
			.content("{\"password\":\"" + password + "\"}"));
	}
}
