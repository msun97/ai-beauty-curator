package com.aibeauty.api.global.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Brevo 메일 발송 API 설정 (app.mail.brevo). app.mail.provider=brevo일 때만 쓴다.
 * apiKey: Brevo API 키 (운영은 환경 변수 BREVO_API_KEY로만 주입), url: 발송 API 주소
 */
@ConfigurationProperties(prefix = "app.mail.brevo")
public record BrevoMailProperties(String apiKey, String url) {
}
