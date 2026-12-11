package com.aibeauty.api.global.mail;

/**
 * 가입되지 않은 이메일로 비밀번호 재설정을 요청했을 때 보내는 안내 메일 요청.
 * 재설정 메일과 같은 경로(커밋 후, 메일 전용 스레드)로 보내 응답 시간으로 가입 여부가 드러나지 않게 한다.
 */
public record PasswordResetUnregisteredMailRequested(String email, String signupUrl) {

	@Override
	public String toString() {
		return "PasswordResetUnregisteredMailRequested[email=" + MailLogMasker.mask(email) + "]";
	}
}
