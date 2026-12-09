package com.aibeauty.api.global.mail;

/**
 * 가입 인증 코드 메일 발송 요청 (FIX-015). 코드를 DB에 저장한 트랜잭션이 커밋된 뒤 따로 발송한다.
 * toString에 코드가 찍히지 않게 한다 (로그 유출 방지).
 */
public record VerificationCodeMailRequested(String email, String code) {

	@Override
	public String toString() {
		return "VerificationCodeMailRequested[email=" + MailLogMasker.mask(email) + "]";
	}
}
