package com.aibeauty.api.user.api.dto;

import jakarta.validation.constraints.Size;

/**
 * 회원 탈퇴 (FIX-012). 본인 확인을 위해 비밀번호를 다시 받는다.
 * 비밀번호가 없는(소셜 전용) 계정은 비워 보내고, 대신 구글 재인증 쿠키로 확인한다 (FIX-010).
 */
public record ReqWithdrawalDTO(
		@Size(max = 100, message = "비밀번호가 맞지 않아요.")
		String password) {
}
