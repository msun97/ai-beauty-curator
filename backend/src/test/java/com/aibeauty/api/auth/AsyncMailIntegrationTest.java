package com.aibeauty.api.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.global.mail.AuthMailSender;

/**
 * 인증 메일을 요청 처리와 분리해 보낸다 (FIX-015). 이 테스트만 비동기 발송을 켠다 (테스트 프로필 기본은 바로 발송).
 * 느린 SMTP는 발송에 2초 걸리는 메일 목(mock)으로 흉내 낸다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.mail.async=true")
class AsyncMailIntegrationTest {

	private static final long SLOW_SMTP_MS = 2_000;
	/** 느린 SMTP(2초)를 기다리지 않았다고 볼 응답 시간 */
	private static final long FAST_RESPONSE_MS = 1_000;

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("인증 코드 요청은 메일 발송(2초)을 기다리지 않고 바로 202, 메일은 메일 전용 스레드에서 나중에 발송된다")
	void verificationCodeDoesNotWaitForSmtp() throws Exception {
		AtomicReference<String> sendingThread = new AtomicReference<>();
		doAnswer(invocation -> {
			sendingThread.set(Thread.currentThread().getName());
			Thread.sleep(SLOW_SMTP_MS);
			return null;
		}).when(mailSender).sendVerificationCode(anyString(), anyString());
		String email = newEmail();

		long elapsed = timed(() -> requestCode(email));

		assertThat(elapsed).isLessThan(FAST_RESPONSE_MS);
		verify(mailSender, timeout(SLOW_SMTP_MS + 3_000)).sendVerificationCode(eq(email), anyString());
		assertThat(sendingThread.get()).startsWith("mail-");
	}

	@Test
	@DisplayName("메일 발송이 실패해도 응답은 202이고 인증 코드는 저장돼 있다 (60초 뒤 다시 받기)")
	void sendFailureStillAccepted() throws Exception {
		doThrow(new IllegalStateException("메일 발송에 실패했습니다.")).when(mailSender)
			.sendVerificationCode(anyString(), anyString());
		String email = newEmail();

		requestCode(email);

		verify(mailSender, timeout(3_000)).sendVerificationCode(eq(email), anyString());
		// 처음 만들 때의 빈 코드(0 64개)가 아니라 새 코드로 저장됐다
		String codeHash = jdbc.queryForObject("SELECT code_hash FROM email_verifications WHERE email = ?", String.class,
				email);
		assertThat(codeHash).isNotEqualTo("0".repeat(64));
	}

	@Test
	@DisplayName("비밀번호 재설정: 가입된 이메일(재설정 메일)과 없는 이메일(미가입 안내 메일)의 응답이 모두 SMTP를 기다리지 않는다 (가입 여부 비노출)")
	void passwordResetTimingDoesNotRevealAccount() throws Exception {
		doAnswer(invocation -> {
			Thread.sleep(SLOW_SMTP_MS);
			return null;
		}).when(mailSender).sendPasswordResetLink(anyString(), anyString());
		doAnswer(invocation -> {
			Thread.sleep(SLOW_SMTP_MS);
			return null;
		}).when(mailSender).sendPasswordResetUnregistered(anyString(), anyString());
		String registered = newEmail();
		mockMvc
			.perform(json(post("/api/auth/signup"),
					VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, registered), "password123")))
			.andExpect(status().isCreated());
		String unknown = newEmail();

		long registeredElapsed = timed(() -> requestReset(registered));
		long unknownElapsed = timed(() -> requestReset(unknown));

		assertThat(registeredElapsed).isLessThan(FAST_RESPONSE_MS);
		assertThat(unknownElapsed).isLessThan(FAST_RESPONSE_MS);
		verify(mailSender, timeout(SLOW_SMTP_MS + 3_000)).sendPasswordResetLink(eq(registered), anyString());
		verify(mailSender, timeout(SLOW_SMTP_MS + 3_000)).sendPasswordResetUnregistered(eq(unknown), anyString());
		verify(mailSender, never()).sendPasswordResetLink(eq(unknown), anyString());
	}

	private void requestCode(String email) throws Exception {
		mockMvc.perform(json(post("/api/auth/email-verification/request"), "{\"email\":\"" + email + "\"}"))
			.andExpect(status().isAccepted());
	}

	private void requestReset(String email) throws Exception {
		mockMvc.perform(json(post("/api/auth/password-reset/request"), "{\"email\":\"" + email + "\"}"))
			.andExpect(status().isAccepted());
	}

	private interface Action {
		void run() throws Exception;
	}

	private static long timed(Action action) throws Exception {
		long start = System.nanoTime();
		action.run();
		return (System.nanoTime() - start) / 1_000_000;
	}

	private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder, String body) {
		return builder.contentType(MediaType.APPLICATION_JSON).header("X-Requested-With", "fetch").content(body);
	}

	private static String newEmail() {
		return "mail-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
	}
}
