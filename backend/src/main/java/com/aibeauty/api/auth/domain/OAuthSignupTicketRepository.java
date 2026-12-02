package com.aibeauty.api.auth.domain;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.LockModeType;

public interface OAuthSignupTicketRepository extends JpaRepository<OAuthSignupTicket, Long> {

	Optional<OAuthSignupTicket> findByTokenHash(String tokenHash);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select t from OAuthSignupTicket t where t.tokenHash = :tokenHash")
	Optional<OAuthSignupTicket> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

	/** 만료됐거나 사용한 티켓 정리 (이메일 원문이 남으므로 오래 두지 않는다) */
	@Transactional
	@Modifying
	@Query("delete from OAuthSignupTicket t where t.expiresAt <= :now or t.usedAt is not null")
	int deleteStale(@Param("now") Instant now);

	/** 회원 탈퇴 시 이메일 원문이 남은 티켓 삭제 */
	@Modifying
	@Query("delete from OAuthSignupTicket t where t.email = :email")
	int deleteByEmail(@Param("email") String email);
}
