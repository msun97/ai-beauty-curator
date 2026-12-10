package com.aibeauty.api.global.mail;

/**
 * 인증 메일 제목·본문. 발송 방식(SMTP, Brevo)이 달라도 같은 문구를 쓴다.
 */
record AuthMailContent(String subject, String text) {

	static AuthMailContent passwordReset(String resetLink) {
		return new AuthMailContent("[pickly] 비밀번호 재설정 안내", """
				pickly 비밀번호 재설정을 요청하셨어요.
				아래 링크를 눌러 새 비밀번호를 설정해 주세요. 링크는 30분 동안 한 번만 쓸 수 있어요.

				%s

				직접 요청하지 않았다면 이 메일을 무시해 주세요. 비밀번호는 바뀌지 않아요.
				""".formatted(resetLink));
	}

	static AuthMailContent verificationCode(String code) {
		return new AuthMailContent("[pickly] 인증 코드 " + code, """
				pickly 회원가입 인증 코드예요.

				인증 코드: %s

				가입 화면에 이 코드를 입력해 주세요. 코드는 10분 동안 유효해요.
				직접 요청하지 않았다면 이 메일을 무시해 주세요.
				""".formatted(code));
	}
}
