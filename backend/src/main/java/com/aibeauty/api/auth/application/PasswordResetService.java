package com.aibeauty.api.auth.application;

import java.time.Clock;
import java.time.Instant;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.global.ratelimit.RateLimitRule;
import com.aibeauty.api.global.ratelimit.RateLimitService;
import com.aibeauty.api.auth.domain.PasswordResetToken;
import com.aibeauty.api.auth.domain.PasswordResetTokenRepository;
import com.aibeauty.api.auth.domain.RevokedReason;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.mail.PasswordResetMailRequested;
import com.aibeauty.api.global.mail.PasswordResetUnregisteredMailRequested;
import com.aibeauty.api.auth.domain.AuthErrorCode;
import com.aibeauty.api.global.security.AuthProperties;
import com.aibeauty.api.global.security.TokenGenerator;
import com.aibeauty.api.user.domain.User;
import com.aibeauty.api.user.domain.UserRepository;

/**
 * 비밀번호 재설정 (FR-AUTH-05).
 */
@Service
public class PasswordResetService {

	private final UserRepository userRepository;
	private final PasswordResetTokenRepository passwordResetTokenRepository;
	private final RefreshTokenService refreshTokenService;
	private final ApplicationEventPublisher events;
	private final RateLimitService rateLimitService;
	private final PasswordEncoder passwordEncoder;
	private final LoginAttemptService loginAttemptService;
	private final LoginEmailKey loginEmailKey;
	private final AuthProperties properties;
	private final Clock clock;

	public PasswordResetService(UserRepository userRepository,
			PasswordResetTokenRepository passwordResetTokenRepository, RefreshTokenService refreshTokenService,
			ApplicationEventPublisher events, RateLimitService rateLimitService, PasswordEncoder passwordEncoder,
			LoginAttemptService loginAttemptService, LoginEmailKey loginEmailKey, AuthProperties properties,
			Clock clock) {
		this.userRepository = userRepository;
		this.passwordResetTokenRepository = passwordResetTokenRepository;
		this.refreshTokenService = refreshTokenService;
		this.events = events;
		this.rateLimitService = rateLimitService;
		this.passwordEncoder = passwordEncoder;
		this.loginAttemptService = loginAttemptService;
		this.loginEmailKey = loginEmailKey;
		this.properties = properties;
		this.clock = clock;
	}

	/**
	 * 가입된 이메일이면 재설정 링크를, 가입되지 않은 이메일이면 "가입된 계정이 없다"는 안내 메일을 보낸다.
	 * 가입 여부는 메일함 주인에게만 알려 주고, 화면(응답)은 결과와 관계없이 같게 둔다.
	 */
	@Transactional
	public void request(String rawEmail) {
		String email = AuthService.normalizeEmail(rawEmail);
		// 받는 이메일 기준 횟수 제한 (FIX-009). 가입 여부를 보기 전에 세야 응답으로 가입 여부가 드러나지 않는다
		rateLimitService.check(RateLimitRule.MAIL_EMAIL, email);
		userRepository.findByEmail(email).ifPresentOrElse(user -> {
			Instant now = clock.instant();
			passwordResetTokenRepository.invalidateAllByUser(user.getId(), now);

			String rawToken = TokenGenerator.newToken();
			passwordResetTokenRepository.save(PasswordResetToken.issue(user, TokenGenerator.hash(rawToken),
					now.plus(properties.passwordReset().tokenTtl()), now));
			// 커밋 후 따로 보낸다 (FIX-015). 응답이 SMTP를 기다리지 않아 응답 시간으로 가입 여부가 드러나지 않는다
			events.publishEvent(new PasswordResetMailRequested(user.getEmail(),
					properties.passwordReset().linkBaseUrl() + "?token=" + rawToken));
		}, () -> events.publishEvent(new PasswordResetUnregisteredMailRequested(email,
				properties.passwordReset().signupUrl())));
	}

	/**
	 * 새 비밀번호로 바꾸고, 기존 로그인 상태(Refresh Token)를 모두 해제한다.
	 * 로그인 제한도 바로 풀어 준다 — 잠금 안내 문구가 "비밀번호를 재설정하면 바로 로그인할 수 있어요"이기 때문 (FIX-006).
	 */
	@Transactional
	public void confirm(String rawToken, String newPassword) {
		Instant now = clock.instant();
		PasswordResetToken token = passwordResetTokenRepository
			.findByTokenHashForUpdate(TokenGenerator.hash(rawToken))
			.filter(t -> t.isUsable(now))
			.orElseThrow(() -> new BusinessException(AuthErrorCode.INVALID_RESET_TOKEN));

		token.markUsed(now);
		User user = token.getUser();
		user.changePassword(passwordEncoder.encode(newPassword), now);
		refreshTokenService.revokeAll(user.getId(), RevokedReason.PASSWORD_RESET);
		loginAttemptService.reset(loginEmailKey.of(user.getEmail()));
	}
}
