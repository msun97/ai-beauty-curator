package com.aibeauty.api.global.mail;

/**
 * 비밀번호 재설정 링크 메일 발송 요청 (FIX-015). 토큰을 DB에 저장한 트랜잭션이 커밋된 뒤 따로 발송한다.
 * toString에 링크(토큰)가 찍히지 않게 한다 (로그 유출 방지).
 */
public record PasswordResetMailRequested(String email, String resetLink) {

	@Override
	public String toString() {
		return "PasswordResetMailRequested[email=" + MailLogMasker.mask(email) + "]";
	}
}
