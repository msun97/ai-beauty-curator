package com.aibeauty.api.auth.application;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.auth.domain.AuthErrorCode;
import com.aibeauty.api.auth.domain.EmailVerificationRepository;
import com.aibeauty.api.auth.domain.OAuthSignupTicketRepository;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.global.ratelimit.RateLimitRule;
import com.aibeauty.api.global.ratelimit.RateLimitService;
import com.aibeauty.api.user.domain.User;
import com.aibeauty.api.user.domain.UserRepository;

/**
 * 회원 탈퇴 (FR-AUTH-04, NFR-PRIV-04, FIX-012).
 *
 * users 행을 지우면 회원에 딸린 개인정보(동의 기록, 토큰, 피부 프로필, 북마크, 비교 목록, 추천 결과 등)는
 * DB의 ON DELETE CASCADE로 함께 지워진다. Refresh Token도 함께 지워지므로 다른 기기의 로그인도 더 이어지지 않는다.
 * 소셜 계정 연결(user_social_accounts)도 CASCADE로 지워져, 같은 구글 계정으로 다시 시작하면 새로 가입한다.
 * 행동 기록(product_actions)은 계정과 FK 없이 actor_key로만 남아, 탈퇴 후에는 누구의 기록인지 알 수 없다.
 */
@Service
public class AccountDeletionService {

	private final UserRepository userRepository;
	private final EmailVerificationRepository emailVerificationRepository;
	private final LoginAttemptService loginAttemptService;
	private final LoginEmailKey loginEmailKey;
	private final PasswordEncoder passwordEncoder;
	private final RateLimitService rateLimitService;
	private final OAuthSignupTicketRepository signupTicketRepository;
	private final WithdrawalReauthProof reauthProof;

	public AccountDeletionService(UserRepository userRepository, EmailVerificationRepository emailVerificationRepository,
			LoginAttemptService loginAttemptService, LoginEmailKey loginEmailKey, PasswordEncoder passwordEncoder,
			RateLimitService rateLimitService, OAuthSignupTicketRepository signupTicketRepository,
			WithdrawalReauthProof reauthProof) {
		this.userRepository = userRepository;
		this.emailVerificationRepository = emailVerificationRepository;
		this.loginAttemptService = loginAttemptService;
		this.loginEmailKey = loginEmailKey;
		this.passwordEncoder = passwordEncoder;
		this.rateLimitService = rateLimitService;
		this.signupTicketRepository = signupTicketRepository;
		this.reauthProof = reauthProof;
	}

	/**
	 * @param password 비밀번호가 있는 계정의 본인 확인
	 * @param reauthProof 비밀번호가 없는(소셜 전용) 계정의 구글 재인증 확인 값 (FIX-010)
	 */
	@Transactional
	public void delete(Long userId, String password, String reauthProof) {
		// 로그인 상태를 빼앗긴 경우 비밀번호를 대입해 보는 것을 막는다. 횟수는 별도 트랜잭션이라 실패해도 남는다
		rateLimitService.check(RateLimitRule.WITHDRAWAL_USER, String.valueOf(userId));

		User user = userRepository.findById(userId)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
		if (user.hasPassword()) {
			if (password == null || password.isBlank()) {
				throw new BusinessException(AuthErrorCode.PASSWORD_REQUIRED);
			}
			if (!passwordEncoder.matches(password, user.getPasswordHash())) {
				throw new BusinessException(AuthErrorCode.PASSWORD_MISMATCH);
			}
		}
		else if (!this.reauthProof.verify(reauthProof, userId)) {
			throw new BusinessException(AuthErrorCode.SOCIAL_REAUTH_REQUIRED);
		}

		String email = user.getEmail();
		// 이메일 원문이 남는 인증 기록과, 이메일 HMAC 값으로 남는 로그인 실패 기록도 지운다
		emailVerificationRepository.deleteByEmail(email);
		signupTicketRepository.deleteByEmail(email);
		loginAttemptService.reset(loginEmailKey.of(email));
		userRepository.delete(user);
		userRepository.flush();
	}
}
