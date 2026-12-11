package com.aibeauty.api.global.security;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import com.aibeauty.api.user.domain.UserRepository;

/**
 * 비밀번호를 바꾸기 전에 발급된 Access Token을 거부한다 (FR-AUTH-05: 재설정 후 기존 로그인 해제).
 *
 * Refresh Token만 해제하면 이미 발급된 Access Token(15분)이 만료될 때까지 다른 브라우저의 로그인이 유지된다.
 * 그래서 요청마다 회원의 비밀번호 변경 시각을 읽어 토큰 발급 당시 값과 비교한다 (기본 키 조회 1회).
 * 탈퇴해 회원이 없어진 경우의 토큰도 함께 거부된다.
 */
public class PasswordChangedTokenValidator implements OAuth2TokenValidator<Jwt> {

	private static final OAuth2TokenValidatorResult REVOKED = OAuth2TokenValidatorResult
		.failure(new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, "비밀번호가 바뀌었거나 없는 회원의 토큰입니다.", null));

	private final UserRepository userRepository;

	public PasswordChangedTokenValidator(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@Override
	public OAuth2TokenValidatorResult validate(Jwt jwt) {
		Long userId;
		try {
			userId = Long.valueOf(jwt.getSubject());
		}
		catch (NumberFormatException e) {
			return REVOKED;
		}
		Optional<Instant> changedAt = userRepository.findPasswordChangedAtById(userId);
		if (changedAt.isEmpty()) {
			return REVOKED;
		}
		return issuedAfterPasswordChange(jwt, changedAt.get()) ? OAuth2TokenValidatorResult.success() : REVOKED;
	}

	private static boolean issuedAfterPasswordChange(Jwt jwt, Instant changedAt) {
		Object claim = jwt.getClaim(AccessTokenProvider.PASSWORD_CHANGED_AT_CLAIM);
		if (claim instanceof Number issuedWith) {
			return issuedWith.longValue() == changedAt.toEpochMilli();
		}
		// 이 검사를 넣기 전에 발급된 토큰: 발급 시각(초 단위)으로 비교한다
		Instant issuedAt = jwt.getIssuedAt();
		return issuedAt != null && !issuedAt.isBefore(changedAt.truncatedTo(ChronoUnit.SECONDS));
	}
}
