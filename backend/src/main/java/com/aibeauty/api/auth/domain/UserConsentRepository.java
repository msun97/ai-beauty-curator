package com.aibeauty.api.auth.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserConsentRepository extends JpaRepository<UserConsent, Long> {

	List<UserConsent> findByUserId(Long userId);

	/** 철회하지 않은(유효한) 동의 */
	List<UserConsent> findByUserIdAndConsentTypeAndWithdrawnAtIsNull(Long userId, ConsentType consentType);
}
