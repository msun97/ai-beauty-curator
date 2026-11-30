package com.aibeauty.api.profile.api;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.profile.api.dto.ReqIngredientPreferenceDTO;
import com.aibeauty.api.profile.api.dto.ResIngredientPreferencesDTO;
import com.aibeauty.api.profile.application.IngredientPreferenceService;

import jakarta.validation.Valid;

/**
 * 선호·기피 성분 설정 (FR-PRF-02, 03). 본인 것만 다룬다 (경로에 회원 ID 없음 - FR-PRF-06).
 * 등록·삭제 후에는 바뀐 목록을 돌려줘 화면이 다시 조회하지 않아도 되게 한다.
 */
@RestController
@RequestMapping("/api/users/me/ingredient-preferences")
public class IngredientPreferenceController {

	private final IngredientPreferenceService ingredientPreferenceService;

	public IngredientPreferenceController(IngredientPreferenceService ingredientPreferenceService) {
		this.ingredientPreferenceService = ingredientPreferenceService;
	}

	@GetMapping
	public ResIngredientPreferencesDTO list(@AuthenticationPrincipal Jwt jwt) {
		return ResIngredientPreferencesDTO.from(ingredientPreferenceService.list(userId(jwt)));
	}

	/** 등록. 같은 목록에 이미 있으면 그대로, 반대쪽 목록에 있으면 409 */
	@PutMapping("/{ingredientId}")
	public ResIngredientPreferencesDTO register(@AuthenticationPrincipal Jwt jwt, @PathVariable long ingredientId,
			@Valid @RequestBody ReqIngredientPreferenceDTO request) {
		ingredientPreferenceService.register(userId(jwt), ingredientId, request.type());
		return list(jwt);
	}

	@DeleteMapping("/{ingredientId}")
	public ResIngredientPreferencesDTO remove(@AuthenticationPrincipal Jwt jwt, @PathVariable long ingredientId) {
		ingredientPreferenceService.remove(userId(jwt), ingredientId);
		return list(jwt);
	}

	private static Long userId(Jwt jwt) {
		return Long.valueOf(jwt.getSubject());
	}
}
