package com.aibeauty.api.global.mail;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MailLogMaskerTest {

	@Test
	@DisplayName("이메일은 앞 2글자와 도메인만 남긴다")
	void masks() {
		assertThat(MailLogMasker.mask("abcdef@gmail.com")).isEqualTo("ab***@gmail.com");
		assertThat(MailLogMasker.mask("a@x.com")).isEqualTo("a***@x.com");
		assertThat(MailLogMasker.mask("broken")).isEqualTo("***");
		assertThat(MailLogMasker.mask(null)).isEqualTo("null");
	}

	@Test
	@DisplayName("메일 요청 이벤트의 toString에는 코드·링크가 들어가지 않는다")
	void eventsHideSecrets() {
		assertThat(new VerificationCodeMailRequested("abcdef@gmail.com", "123456").toString())
			.doesNotContain("123456")
			.contains("ab***@gmail.com");
		assertThat(new PasswordResetMailRequested("abcdef@gmail.com", "http://x/reset?token=SECRET").toString())
			.doesNotContain("SECRET");
	}
}
