package com.aibeauty.api.global.mail;

/** 로그에 남길 이메일 가리기: 앞 2글자만 남긴다 (ab***@gmail.com) */
public final class MailLogMasker {

	private MailLogMasker() {
	}

	public static String mask(String email) {
		if (email == null) {
			return "null";
		}
		int at = email.indexOf('@');
		if (at <= 0) {
			return "***";
		}
		String local = email.substring(0, at);
		return local.substring(0, Math.min(2, local.length())) + "***" + email.substring(at);
	}
}
