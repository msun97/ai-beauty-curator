package com.aibeauty.api.auth.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 소셜 첫 로그인 후 가입 (FIX-010). 이메일은 구글이 확인해 준 값을 가입 티켓 쿠키로 찾으므로 받지 않는다.
 * 동의 항목은 이메일 가입과 같다 (만 14세 이상, 이용약관, 개인정보, 피부 정보 별도 동의).
 */
public record ReqSocialSignupDTO(
		@Size(max = 20, message = "닉네임은 20자 이하로 입력해 주세요.")
		String nickname,

		@NotNull(message = "약관 동의 정보가 필요해요.")
		@Valid
		ReqSignupDTO.Agreements agreements) {
}
