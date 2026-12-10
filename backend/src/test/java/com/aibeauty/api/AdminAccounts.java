package com.aibeauty.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.aibeauty.api.auth.VerifiedEmails;
import com.aibeauty.api.global.security.AuthCookies;

import jakarta.servlet.http.Cookie;

/** 관리자 API 테스트용 계정: 가입한 회원과, DB에서 ADMIN으로 바꾼 뒤 다시 로그인한 관리자 */
public final class AdminAccounts {

	private final MockMvc mockMvc;
	private final JdbcTemplate jdbc;

	public AdminAccounts(MockMvc mockMvc, JdbcTemplate jdbc) {
		this.mockMvc = mockMvc;
		this.jdbc = jdbc;
	}

	/** 일반 회원의 로그인 쿠키 */
	public Cookie member() throws Exception {
		return signup(email());
	}

	/** 관리자의 로그인 쿠키 (역할이 담긴 토큰을 받으려고 다시 로그인한다) */
	public Cookie admin() throws Exception {
		String email = email();
		signup(email);
		jdbc.update("UPDATE users SET role = 'ADMIN' WHERE email = ?", email);
		return mockMvc
			.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
			.andExpect(status().isOk())
			.andReturn().getResponse().getCookie(AuthCookies.ACCESS_TOKEN);
	}

	public static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder, Cookie cookie) {
		return builder.header("X-Requested-With", "fetch").cookie(cookie);
	}

	private Cookie signup(String email) throws Exception {
		return mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getCookie(AuthCookies.ACCESS_TOKEN);
	}

	private static String email() {
		return "admin-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
	}
}
