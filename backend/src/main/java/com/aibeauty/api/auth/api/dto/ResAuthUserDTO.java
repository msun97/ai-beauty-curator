package com.aibeauty.api.auth.api.dto;

import com.aibeauty.api.user.domain.User;

/**
 * hasPassword: 비밀번호가 있는 계정인지. 없으면(소셜 전용 - FIX-010) 탈퇴 화면은 비밀번호 대신 구글 재인증을 받는다
 */
public record ResAuthUserDTO(Long id, String email, String nickname, String role, boolean hasPassword) {

	public static ResAuthUserDTO from(User user) {
		return new ResAuthUserDTO(user.getId(), user.getEmail(), user.getNickname(), user.getRole().name(),
				user.hasPassword());
	}
}
