package com.aibeauty.api.global.mail;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Brevo 발송 API(HTTPS)로 메일을 보낸다. app.mail.provider=brevo 일 때만 등록된다.
 *
 * Render 무료 인스턴스는 SMTP 포트(25·465·587)로 나가는 연결을 막아 Gmail SMTP가 동작하지 않는다.
 * HTTPS(443)는 막히지 않으므로 HTTP API로 보낸다. 보내는 주소(MAIL_FROM)는 Brevo에서 인증한 발신자여야 한다.
 * API 키는 헤더로만 보내고 로그·예외 메시지에 남기지 않는다.
 */
@Component
@ConditionalOnProperty(prefix = "app.mail", name = "provider", havingValue = "brevo")
public class BrevoAuthMailSender implements AuthMailSender {

	private static final Logger log = LoggerFactory.getLogger(BrevoAuthMailSender.class);

	record Address(String email, String name) {
	}

	record Body(Address sender, List<Address> to, String subject, String textContent) {
	}

	private final MailProperties mail;
	private final String url;
	private final RestClient restClient;

	@Autowired
	public BrevoAuthMailSender(MailProperties mail, BrevoMailProperties brevo) {
		this(mail, brevo, RestClient.builder().requestFactory(requestFactory()));
	}

	/** 테스트에서 가짜 서버를 붙일 수 있도록 빌더를 받는다 */
	BrevoAuthMailSender(MailProperties mail, BrevoMailProperties brevo, RestClient.Builder builder) {
		if (mail.from() == null || mail.from().isBlank()) {
			throw new IllegalStateException("app.mail.provider=brevo이면 보내는 주소(MAIL_FROM)가 필요합니다.");
		}
		if (brevo.apiKey() == null || brevo.apiKey().isBlank()) {
			throw new IllegalStateException("app.mail.provider=brevo이면 BREVO_API_KEY가 필요합니다.");
		}
		this.mail = mail;
		this.url = brevo.url();
		this.restClient = builder
			.defaultHeader("api-key", brevo.apiKey())
			.build();
	}

	private static JdkClientHttpRequestFactory requestFactory() {
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
		factory.setReadTimeout(Duration.ofSeconds(10));
		return factory;
	}

	@Override
	public void sendPasswordResetLink(String email, String resetLink) {
		send(email, AuthMailContent.passwordReset(resetLink));
	}

	@Override
	public void sendPasswordResetUnregistered(String email, String signupUrl) {
		send(email, AuthMailContent.passwordResetUnregistered(signupUrl));
	}

	@Override
	public void sendVerificationCode(String email, String code) {
		send(email, AuthMailContent.verificationCode(code));
	}

	private void send(String to, AuthMailContent content) {
		Body body = new Body(new Address(mail.from(), mail.fromName()), List.of(new Address(to, null)),
				content.subject(), content.text());
		try {
			restClient.post()
				.uri(url)
				.contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.toBodilessEntity();
		}
		catch (RestClientResponseException e) {
			// 응답 본문에는 받는 주소가 들어 있을 수 있어 상태 코드만 남긴다 (401: 키 오류, 400: 인증 안 된 발신자 등)
			log.warn("Brevo 메일 API 응답 오류: status={}", e.getStatusCode().value());
			throw new IllegalStateException("메일 발송에 실패했습니다.", e);
		}
		catch (RestClientException e) {
			throw new IllegalStateException("메일 발송에 실패했습니다.", e);
		}
	}
}
