package com.aibeauty.api.auth.application;

import java.time.Clock;
import java.time.Instant;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.auth.application.AuthService.AuthResult;
import com.aibeauty.api.auth.domain.AuthErrorCode;
import com.aibeauty.api.auth.domain.OAuthSignupTicket;
import com.aibeauty.api.auth.domain.OAuthSignupTicketRepository;
import com.aibeauty.api.auth.domain.SocialProvider;
import com.aibeauty.api.auth.domain.UserSocialAccount;
import com.aibeauty.api.auth.domain.UserSocialAccountRepository;
import com.aibeauty.api.auth.oauth.GoogleOAuthClient.GoogleIdentity;
import com.aibeauty.api.auth.oauth.SocialLoginError;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.security.OAuthProperties;
import com.aibeauty.api.global.security.TokenGenerator;
import com.aibeauty.api.user.domain.User;
import com.aibeauty.api.user.domain.UserRepository;

/**
 * 소셜 계정으로 회원 찾기·연결·가입 (FIX-010, FR-AUTH-06). 외부 호출 없이 DB 작업만 한다.
 *
 * 연결 정책:
 * - 이미 연결된 소셜 계정(제공자 + 사용자 식별자)이면 그 회원으로 로그인한다.
 * - 같은 이메일의 회원이 있으면, 소셜 쪽 이메일이 인증된 경우에만 자동으로 연결한다.
 *   이메일 가입은 FIX-008부터 인증 코드 확인을 거쳐야만 가능해 기존 회원의 이메일은 모두 인증된 것으로 본다.
 * - 회원이 없으면 바로 만들지 않고 가입 티켓을 발급한다. 약관 동의를 받은 뒤 {@link #signup}에서 가입한다.
 */
@Service
public class SocialAccountService {

	private final UserRepository userRepository;
	private final UserSocialAccountRepository socialAccountRepository;
	private final OAuthSignupTicketRepository signupTicketRepository;
	private final AuthService authService;
	private final OAuthProperties properties;
	private final Clock clock;

	public SocialAccountService(UserRepository userRepository, UserSocialAccountRepository socialAccountRepository,
			OAuthSignupTicketRepository signupTicketRepository, AuthService authService, OAuthProperties properties,
			Clock clock) {
		this.userRepository = userRepository;
		this.socialAccountRepository = socialAccountRepository;
		this.signupTicketRepository = signupTicketRepository;
		this.authService = authService;
		this.properties = properties;
		this.clock = clock;
	}

	/** 로그인·가입 콜백 처리 */
	@Transactional
	public Resolution resolveForLogin(SocialProvider provider, GoogleIdentity identity) {
		Instant now = clock.instant();
		UserSocialAccount linked = socialAccountRepository
			.findByProviderAndProviderUserId(provider, identity.subject())
			.orElse(null);
		if (linked != null) {
			return new LoggedIn(authService.issueTokens(linked.getUser()));
		}
		if (!identity.emailVerified()) {
			return new Failed(SocialLoginError.EMAIL_NOT_VERIFIED);
		}

		String email = AuthService.normalizeEmail(identity.email());
		User user = userRepository.findByEmail(email).orElse(null);
		if (user != null) {
			if (socialAccountRepository.existsByUserIdAndProvider(user.getId(), provider)) {
				// 같은 이메일의 회원에 이미 다른 구글 계정이 연결됨 (구글 계정의 이메일이 바뀐 경우 등)
				return new Failed(SocialLoginError.ACCOUNT_CONFLICT);
			}
			try {
				socialAccountRepository.saveAndFlush(UserSocialAccount.link(user, provider, identity.subject(), now));
			}
			catch (DataIntegrityViolationException e) {
				// 같은 계정으로 동시에 연결한 경우
				return new Failed(SocialLoginError.ACCOUNT_CONFLICT);
			}
			return new LoggedIn(authService.issueTokens(user));
		}

		String token = TokenGenerator.newToken();
		signupTicketRepository.save(OAuthSignupTicket.issue(TokenGenerator.hash(token), provider, identity.subject(),
				email, now.plus(properties.signupTicketTtl()), now));
		return new SignupRequired(token);
	}

	/** 탈퇴 전 재인증 콜백 처리: 이 소셜 계정이 연결된 회원 ID */
	@Transactional(readOnly = true)
	public Resolution resolveForReauth(SocialProvider provider, GoogleIdentity identity) {
		return socialAccountRepository.findByProviderAndProviderUserId(provider, identity.subject())
			.<Resolution>map(account -> new Reauthenticated(account.getUser().getId()))
			.orElse(new Failed(SocialLoginError.NOT_LINKED));
	}

	/** 동의 화면에 보여줄 가입 예정 이메일. 티켓이 없거나 만료·사용됐으면 INVALID_SOCIAL_SIGNUP_TICKET */
	@Transactional(readOnly = true)
	public String ticketEmail(String ticketToken) {
		return usableTicket(ticketToken, false).getEmail();
	}

	/**
	 * 약관 동의 후 가입하고 로그인 상태로 만든다. 티켓 사용 처리도 같은 트랜잭션이라 가입이 실패하면 티켓을 다시 쓸 수 있다.
	 */
	@Transactional
	public AuthResult signup(String ticketToken, String nickname, boolean agreedAgeOver14, boolean agreedTerms,
			boolean agreedPrivacy, boolean agreedSkinData) {
		AuthService.requireSignupConsents(agreedAgeOver14, agreedTerms, agreedPrivacy, agreedSkinData);
		Instant now = clock.instant();
		OAuthSignupTicket ticket = usableTicket(ticketToken, true);
		ticket.markUsed(now);
		// 그 사이 같은 이메일로 가입했거나 같은 구글 계정으로 가입이 끝난 경우: 구글로 다시 시작하면 자동 연결·로그인된다
		if (userRepository.existsByEmail(ticket.getEmail())
				|| socialAccountRepository.findByProviderAndProviderUserId(ticket.getProvider(), ticket.getProviderUserId())
					.isPresent()) {
			throw new BusinessException(AuthErrorCode.INVALID_SOCIAL_SIGNUP_TICKET);
		}

		User user;
		try {
			user = userRepository.saveAndFlush(User.createSocial(ticket.getEmail(),
					AuthService.resolveNickname(nickname, ticket.getEmail()), now));
			socialAccountRepository.saveAndFlush(
					UserSocialAccount.link(user, ticket.getProvider(), ticket.getProviderUserId(), now));
		}
		catch (DataIntegrityViolationException e) {
			// 확인과 저장 사이에 같은 이메일·같은 구글 계정으로 동시에 가입한 경우
			throw new BusinessException(AuthErrorCode.INVALID_SOCIAL_SIGNUP_TICKET);
		}
		authService.recordSignupConsents(user, now);
		return authService.issueTokens(user);
	}

	private OAuthSignupTicket usableTicket(String ticketToken, boolean forUpdate) {
		if (ticketToken == null || ticketToken.isBlank()) {
			throw new BusinessException(AuthErrorCode.INVALID_SOCIAL_SIGNUP_TICKET);
		}
		String hash = TokenGenerator.hash(ticketToken);
		Instant now = clock.instant();
		return (forUpdate ? signupTicketRepository.findByTokenHashForUpdate(hash)
				: signupTicketRepository.findByTokenHash(hash))
			.filter(t -> t.isUsable(now))
			.orElseThrow(() -> new BusinessException(AuthErrorCode.INVALID_SOCIAL_SIGNUP_TICKET));
	}

	public sealed interface Resolution permits LoggedIn, SignupRequired, Reauthenticated, Failed {
	}

	public record LoggedIn(AuthResult result) implements Resolution {
	}

	/** @param ticketToken 가입 티켓 원문 (쿠키로만 내려준다) */
	public record SignupRequired(String ticketToken) implements Resolution {
	}

	public record Reauthenticated(Long userId) implements Resolution {
	}

	public record Failed(SocialLoginError error) implements Resolution {
	}
}
