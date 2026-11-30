package com.aibeauty.api.profile.api;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.profile.api.dto.ReqSkinProfileDTO;
import com.aibeauty.api.profile.api.dto.ResSkinProfileDTO;
import com.aibeauty.api.profile.application.SkinProfileService;

import jakarta.validation.Valid;

/**
 * 내 피부 프로필 (FR-PRF-01, 04). 경로에 회원 ID가 없어 본인 것만 다룬다 (FR-PRF-06).
 * 선택지(타입·고민·카테고리 이름과 입력 제한)는 GET /api/skin-profile/options.
 */
@RestController
@RequestMapping("/api/users/me/skin-profile")
public class SkinProfileController {

	private final SkinProfileService skinProfileService;

	public SkinProfileController(SkinProfileService skinProfileService) {
		this.skinProfileService = skinProfileService;
	}

	/** 아직 입력하지 않았으면 404 SKIN_PROFILE_NOT_FOUND (화면은 프로필 입력으로 보낸다) */
	@GetMapping
	public ResSkinProfileDTO get(@AuthenticationPrincipal Jwt jwt) {
		return skinProfileService.get(userId(jwt));
	}

	/** 저장·수정 (전체 교체). 저장된 프로필을 돌려준다 */
	@PutMapping
	public ResSkinProfileDTO save(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReqSkinProfileDTO request) {
		return skinProfileService.save(userId(jwt), request);
	}

	private static Long userId(Jwt jwt) {
		return Long.valueOf(jwt.getSubject());
	}
}
