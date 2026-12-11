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

	static AuthMailContent passwordResetUnregistered(String signupUrl) {
		return new AuthMailContent("[pickly] 비밀번호 재설정 안내", """
				pickly 비밀번호 재설정을 요청하셨어요.
				하지만 이 이메일 주소로 가입된 계정이 없어요.

				다른 이메일로 가입하셨다면 그 이메일로 다시 요청해 주세요.
				구글 등 소셜 계정으로 가입하셨다면 로그인 화면에서 해당 버튼으로 로그인해 주세요.
				아직 가입하지 않으셨다면 아래 링크에서 가입할 수 있어요.

				%s

				직접 요청하지 않았다면 이 메일을 무시해 주세요.
				""".formatted(signupUrl));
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
