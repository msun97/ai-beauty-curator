package com.aibeauty.api.global.mail;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class BrevoAuthMailSenderTest {

	private static final String URL = "https://brevo.test/v3/smtp/email";
	private static final MailProperties MAIL = new MailProperties("brevo", "sender@example.com", "pickly");
	private static final BrevoMailProperties BREVO = new BrevoMailProperties("test-api-key", URL);

	private MockRestServiceServer server;
	private BrevoAuthMailSender sender;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		sender = new BrevoAuthMailSender(MAIL, BREVO, builder);
	}

	@Test
	@DisplayName("인증 코드 메일: API 키 헤더, 보내는 사람(pickly), 받는 사람, 제목·본문에 코드")
	void verificationCode() {
		server.expect(requestTo(URL))
			.andExpect(method(HttpMethod.POST))
			.andExpect(header("api-key", "test-api-key"))
			.andExpect(jsonPath("$.sender.email").value("sender@example.com"))
			.andExpect(jsonPath("$.sender.name").value("pickly"))
			.andExpect(jsonPath("$.to[0].email").value("user@example.com"))
			.andExpect(jsonPath("$.subject").value(Matchers.containsString("123456")))
			.andExpect(jsonPath("$.textContent").value(Matchers.allOf(Matchers.containsString("123456"), Matchers.containsString("10분"))))
			.andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body("{\"messageId\":\"<x@brevo>\"}"));

		sender.sendVerificationCode("user@example.com", "123456");

		server.verify();
	}

	@Test
	@DisplayName("비밀번호 재설정 메일: 본문에 링크")
	void passwordReset() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.textContent").value(Matchers.containsString("reset-password?token=abc")))
			.andRespond(withStatus(HttpStatus.CREATED));

		sender.sendPasswordResetLink("user@example.com", "http://localhost:3100/reset-password?token=abc");

		server.verify();
	}

	@Test
	@DisplayName("API 오류 응답이면 예외 (발송 스레드에서 경고 로그로 처리)")
	void apiError() {
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

		assertThatThrownBy(() -> sender.sendVerificationCode("user@example.com", "123456"))
			.isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("보내는 주소나 API 키가 없으면 기동 실패")
	void requiresFromAndKey() {
		assertThatThrownBy(() -> new BrevoAuthMailSender(new MailProperties("brevo", "", "pickly"), BREVO))
			.isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> new BrevoAuthMailSender(MAIL, new BrevoMailProperties("", URL)))
			.isInstanceOf(IllegalStateException.class);
	}
}
