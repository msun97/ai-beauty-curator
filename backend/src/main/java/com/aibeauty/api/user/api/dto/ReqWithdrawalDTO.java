package com.aibeauty.api.user.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 회원 탈퇴 (FIX-012). 본인 확인을 위해 비밀번호를 다시 받는다 */
public record ReqWithdrawalDTO(
		@NotBlank(message = "비밀번호를 입력해 주세요.")
		@Size(max = 100, message = "비밀번호가 맞지 않아요.")
		String password) {
}
