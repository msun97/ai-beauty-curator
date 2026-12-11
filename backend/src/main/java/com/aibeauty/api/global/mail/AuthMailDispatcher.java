package com.aibeauty.api.global.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 인증 메일을 요청 처리와 분리해 보낸다 (FIX-015).
 *
 * - 코드·토큰을 저장한 트랜잭션이 커밋된 뒤에만 보낸다. 저장이 실패(롤백)하면 메일도 나가지 않는다.
 * - 메일 전용 스레드에서 보내 응답이 SMTP를 기다리지 않는다. 비밀번호 재설정은 가입 여부에 따라 보내는 메일이
 *   다르지만 응답 시간은 같아 가입 여부가 드러나지 않는다 (FR-AUTH-05).
 * - 발송 실패는 경고 로그로만 남긴다. 사용자 응답은 이미 202로 끝났고, 사용자는 60초 뒤 다시 받을 수 있다.
 *   로그에는 가린 이메일만 남기고 인증 코드·재설정 링크는 남기지 않는다.
 */
@Component
public class AuthMailDispatcher {

	private static final Logger log = LoggerFactory.getLogger(AuthMailDispatcher.class);

	private final AuthMailSender mailSender;

	public AuthMailDispatcher(AuthMailSender mailSender) {
		this.mailSender = mailSender;
	}

	@Async(MailAsyncConfig.MAIL_EXECUTOR)
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void on(VerificationCodeMailRequested event) {
		send("인증 코드", event.email(), () -> mailSender.sendVerificationCode(event.email(), event.code()));
	}

	@Async(MailAsyncConfig.MAIL_EXECUTOR)
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void on(PasswordResetMailRequested event) {
		send("비밀번호 재설정", event.email(), () -> mailSender.sendPasswordResetLink(event.email(), event.resetLink()));
	}

	@Async(MailAsyncConfig.MAIL_EXECUTOR)
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void on(PasswordResetUnregisteredMailRequested event) {
		send("비밀번호 재설정(미가입 안내)", event.email(),
				() -> mailSender.sendPasswordResetUnregistered(event.email(), event.signupUrl()));
	}

	private static void send(String kind, String email, Runnable sending) {
		try {
			sending.run();
		}
		catch (RuntimeException e) {
			// 원인 메시지에 SMTP 응답이 들어 있을 수 있어 예외 종류와 원인 종류만 남긴다
			Throwable cause = e.getCause() != null ? e.getCause() : e;
			log.warn("{} 메일 발송 실패: to={}, error={}", kind, MailLogMasker.mask(email), cause.getClass().getSimpleName());
		}
	}
}
