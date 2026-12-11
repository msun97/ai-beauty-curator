package com.aibeauty.api.user.domain;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByEmail(String email);

	boolean existsByEmail(String email);

	/** Access Token 검증용: 비밀번호를 마지막으로 바꾼 시각만 읽는다 (회원이 없으면 빈 값) */
	@Query("select u.passwordChangedAt from User u where u.id = :id")
	Optional<Instant> findPasswordChangedAtById(@Param("id") Long id);

	/** 같은 회원의 동의 변경(철회·재동의)을 한 번에 하나씩 처리하기 위한 행 잠금 (FIX-013) */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from User u where u.id = :id")
	Optional<User> findByIdForUpdate(@Param("id") Long id);
}
