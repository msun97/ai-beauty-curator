package com.aibeauty.api.auth.domain;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserSocialAccountRepository extends JpaRepository<UserSocialAccount, Long> {

	@EntityGraph(attributePaths = "user")
	Optional<UserSocialAccount> findByProviderAndProviderUserId(SocialProvider provider, String providerUserId);

	boolean existsByUserIdAndProvider(Long userId, SocialProvider provider);
}
