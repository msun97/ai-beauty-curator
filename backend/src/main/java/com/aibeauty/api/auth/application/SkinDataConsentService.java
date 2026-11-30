package com.aibeauty.api.auth.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.auth.domain.AuthErrorCode;
import com.aibeauty.api.auth.domain.ConsentType;
import com.aibeauty.api.auth.domain.UserConsent;
import com.aibeauty.api.auth.domain.UserConsentRepository;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.global.security.AuthProperties;
import com.aibeauty.api.user.domain.User;
import com.aibeauty.api.user.domain.UserRepository;

/**
 * 피부 정보 수집·이용 동의의 조회·철회·재동의 (NFR-PRIV-01, NFR-LEG-04, FIX-013).
 *
 * 철회하면 동의 기록에 철회 시각을 남기고, 피부 정보를 바로 지운다:
 * 피부 프로필, 피부 고민, 관심 카테고리, 선호·기피 성분, 추천 결과(계산에 쓴 프로필 사본 포함).
 * 다시 동의하면 새 동의 기록을 남기고, 피부 프로필은 처음부터 다시 입력한다.
 * 궁합·추천처럼 피부 정보가 필요한 기능은 {@link #requireConsent(Long)}로 동의 여부를 먼저 확인한다.
 */
@Service
public class SkinDataConsentService {

	/** 철회 시 지우는 피부 정보 테이블 (모두 user_id 컬럼으로 회원과 연결) */
	static final List<String> SKIN_DATA_TABLES = List.of("user_skin_profiles", "user_skin_concerns",
			"user_interest_categories", "user_ingredient_preferences", "recommendations");

	private final UserRepository userRepository;
	private final UserConsentRepository userConsentRepository;
	private final JdbcTemplate jdbc;
	private final AuthProperties properties;
	private final Clock clock;

	public SkinDataConsentService(UserRepository userRepository, UserConsentRepository userConsentRepository,
			JdbcTemplate jdbc, AuthProperties properties, Clock clock) {
		this.userRepository = userRepository;
		this.userConsentRepository = userConsentRepository;
		this.jdbc = jdbc;
		this.properties = properties;
		this.clock = clock;
	}

	/** 지금 유효한 동의. 동의하지 않았으면 agreedAt이 null */
	@Transactional(readOnly = true)
	public Status status(Long userId) {
		return new Status(activeConsents(userId).stream()
			.map(UserConsent::getAgreedAt)
			.max(Comparator.naturalOrder())
			.orElse(null));
	}

	/** 동의하지 않은 상태면 SKIN_DATA_CONSENT_REQUIRED (궁합·추천 등 피부 정보가 필요한 기능에서 먼저 호출) */
	@Transactional(readOnly = true)
	public void requireConsent(Long userId) {
		if (activeConsents(userId).isEmpty()) {
			throw new BusinessException(AuthErrorCode.SKIN_DATA_CONSENT_REQUIRED);
		}
	}

	/** 철회: 동의 기록에 철회 시각을 남기고 피부 정보를 지운다. 이미 철회한 상태에서 다시 불러도 결과는 같다 */
	@Transactional
	public void withdraw(Long userId) {
		lockUser(userId);
		Instant now = clock.instant();
		activeConsents(userId).forEach(consent -> consent.withdraw(now));
		for (String table : SKIN_DATA_TABLES) {
			jdbc.update("DELETE FROM " + table + " WHERE user_id = ?", userId);
		}
	}

	/** 재동의: 현재 약관 버전으로 새 동의 기록을 남긴다. 이미 동의한 상태면 그대로 둔다 */
	@Transactional
	public void agree(Long userId) {
		User user = lockUser(userId);
		if (activeConsents(userId).isEmpty()) {
			userConsentRepository
				.save(UserConsent.agree(user, ConsentType.SKIN_DATA, properties.termsVersion(), clock.instant()));
		}
	}

	private List<UserConsent> activeConsents(Long userId) {
		return userConsentRepository.findByUserIdAndConsentTypeAndWithdrawnAtIsNull(userId, ConsentType.SKIN_DATA);
	}

	/** 같은 회원의 철회·재동의가 동시에 와도 한 번에 하나씩 처리한다. 탈퇴한 계정이면 401 */
	private User lockUser(Long userId) {
		return userRepository.findByIdForUpdate(userId)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
	}

	/** @param agreedAt 유효한 동의 시각. 동의하지 않았으면 null */
	public record Status(Instant agreedAt) {

		public boolean agreed() {
			return agreedAt != null;
		}
	}
}
