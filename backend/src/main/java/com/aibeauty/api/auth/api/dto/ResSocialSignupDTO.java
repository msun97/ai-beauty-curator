package com.aibeauty.api.auth.api.dto;

/** 소셜 가입 동의 화면에 보여줄 정보 (FIX-010). email: 구글 계정 이메일 (가입될 이메일) */
public record ResSocialSignupDTO(String email) {
}
