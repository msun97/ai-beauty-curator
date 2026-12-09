package com.aibeauty.api.auth.application;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.aibeauty.api.global.security.AuthProperties;
import com.aibeauty.api.global.security.Hmac;

/**
 * 비밀번호가 없는(소셜 전용) 계정이 탈퇴 전에 구글로 다시 인증했다는 확인 값 (FIX-010, FIX-012).
 * 값: "회원ID.만료시각(초).HMAC". 서버 비밀키로 서명해 DB 없이 검증하고, 탈퇴 API 경로로만 보내는 HttpOnly 쿠키에 담는다.
 */
@Component
public class WithdrawalReauthProof {

	/** 같은 비밀키를 쓰는 다른 용도와 섞이지 않게 HMAC 입력 앞에 붙인다 */
	private static final String PREFIX = "withdrawal-reauth:";

	private final SecretKeySpec key;
	private final Clock clock;

	public WithdrawalReauthProof(AuthProperties properties, Clock clock) {
		this.key = Hmac.key(properties.jwt().secret());
		this.clock = clock;
	}

	public String issue(Long userId, Duration ttl) {
		long expiresAt = clock.instant().plus(ttl).getEpochSecond();
		return userId + "." + expiresAt + "." + sign(userId, expiresAt);
	}

	/** 이 회원의 것이고, 만료되지 않았고, 서명이 맞으면 true */
	public boolean verify(String value, Long userId) {
		if (value == null || value.isBlank()) {
			return false;
		}
		String[] parts = value.split("\\.", -1);
		if (parts.length != 3) {
			return false;
		}
		try {
			long valueUserId = Long.parseLong(parts[0]);
			long expiresAt = Long.parseLong(parts[1]);
			return valueUserId == userId
					&& Instant.ofEpochSecond(expiresAt).isAfter(clock.instant())
					&& MessageDigest.isEqual(sign(valueUserId, expiresAt).getBytes(StandardCharsets.UTF_8),
							parts[2].getBytes(StandardCharsets.UTF_8));
		}
		catch (NumberFormatException e) {
			return false;
		}
	}

	private String sign(long userId, long expiresAt) {
		return Hmac.sha256Hex(key, PREFIX + userId + ":" + expiresAt);
	}
}
