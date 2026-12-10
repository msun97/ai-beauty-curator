package com.aibeauty.api.global.mail;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({ MailProperties.class, BrevoMailProperties.class })
public class MailConfig {
}
