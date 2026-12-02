package com.aibeauty.api.auth.domain;

import java.time.Instant;

import com.aibeauty.api.user.domain.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원과 소셜 계정의 연결 (FIX-010). 소셜 계정은 제공자의 사용자 식별자(구글 sub)로 찾는다.
 * 소셜 계정의 이메일은 바뀔 수 있어 연결 기준으로 쓰지 않는다.
 */
@Entity
@Table(name = "user_social_accounts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserSocialAccount {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id")
	private User user;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private SocialProvider provider;

	@Column(nullable = false)
	private String providerUserId;

	@Column(nullable = false)
	private Instant createdAt;

	private UserSocialAccount(User user, SocialProvider provider, String providerUserId, Instant now) {
		this.user = user;
		this.provider = provider;
		this.providerUserId = providerUserId;
		this.createdAt = now;
	}

	public static UserSocialAccount link(User user, SocialProvider provider, String providerUserId, Instant now) {
		return new UserSocialAccount(user, provider, providerUserId, now);
	}
}
