package com.aibeauty.api.auth.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 소셜 첫 로그인 후 약관 동의를 받기 전까지의 1회용 가입 티켓 (FIX-010).
 * 동의 전에는 회원을 만들지 않고, 제공자가 확인해 준 계정 정보만 잠시 보관한다. 토큰은 해시만 저장한다.
 */
@Entity
@Table(name = "oauth_signup_tickets")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OAuthSignupTicket {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true)
	private String tokenHash;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private SocialProvider provider;

	@Column(nullable = false)
	private String providerUserId;

	/** 제공자가 인증된 것으로 확인해 준 이메일 (소문자) */
	@Column(nullable = false)
	private String email;

	@Column(nullable = false)
	private Instant expiresAt;

	private Instant usedAt;

	@Column(nullable = false)
	private Instant createdAt;

	private OAuthSignupTicket(String tokenHash, SocialProvider provider, String providerUserId, String email,
			Instant expiresAt, Instant now) {
		this.tokenHash = tokenHash;
		this.provider = provider;
		this.providerUserId = providerUserId;
		this.email = email;
		this.expiresAt = expiresAt;
		this.createdAt = now;
	}

	public static OAuthSignupTicket issue(String tokenHash, SocialProvider provider, String providerUserId,
			String email, Instant expiresAt, Instant now) {
		return new OAuthSignupTicket(tokenHash, provider, providerUserId, email, expiresAt, now);
	}

	public boolean isUsable(Instant now) {
		return usedAt == null && expiresAt.isAfter(now);
	}

	public void markUsed(Instant now) {
		this.usedAt = now;
	}
}
