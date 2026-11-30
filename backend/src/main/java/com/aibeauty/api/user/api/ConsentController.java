package com.aibeauty.api.user.api;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.auth.application.SkinDataConsentService;
import com.aibeauty.api.user.api.dto.ResSkinDataConsentDTO;

/**
 * 피부 정보 수집·이용 동의 (FIX-013). 조회(GET), 다시 동의(PUT), 철회(DELETE).
 * 변경 후에는 바뀐 상태를 돌려줘 화면이 다시 조회하지 않아도 되게 한다.
 */
@RestController
@RequestMapping("/api/users/me/consents/skin-data")
public class ConsentController {

	private final SkinDataConsentService skinDataConsentService;

	public ConsentController(SkinDataConsentService skinDataConsentService) {
		this.skinDataConsentService = skinDataConsentService;
	}

	@GetMapping
	public ResSkinDataConsentDTO get(@AuthenticationPrincipal Jwt jwt) {
		return ResSkinDataConsentDTO.from(skinDataConsentService.status(userId(jwt)));
	}

	@PutMapping
	public ResSkinDataConsentDTO agree(@AuthenticationPrincipal Jwt jwt) {
		skinDataConsentService.agree(userId(jwt));
		return ResSkinDataConsentDTO.from(skinDataConsentService.status(userId(jwt)));
	}

	@DeleteMapping
	public ResSkinDataConsentDTO withdraw(@AuthenticationPrincipal Jwt jwt) {
		skinDataConsentService.withdraw(userId(jwt));
		return ResSkinDataConsentDTO.from(skinDataConsentService.status(userId(jwt)));
	}

	private static Long userId(Jwt jwt) {
		return Long.valueOf(jwt.getSubject());
	}
}
