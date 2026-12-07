package com.aibeauty.api.compat.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.compat.api.dto.ResRecommendationDTO;
import com.aibeauty.api.compat.application.RecommendationService;

import jakarta.validation.constraints.Size;

/**
 * 개인화 추천 (FR-REC-03·04·07). 본인 것만 다룬다 (경로에 회원 ID 없음).
 * 피부 정보 동의를 철회했으면 403 SKIN_DATA_CONSENT_REQUIRED, 피부 프로필이 없으면 404 SKIN_PROFILE_NOT_FOUND.
 *
 * <p>화면 흐름: 처음 들어오면 latest를 보여주고, 없거나(404) profileChanged면 POST로 새로 추천받는다.
 */
@RestController
@RequestMapping("/api/users/me/recommendations")
public class RecommendationController {

	private final RecommendationService recommendationService;
	private final RecommendationResponder responder;

	public RecommendationController(RecommendationService recommendationService, RecommendationResponder responder) {
		this.recommendationService = recommendationService;
		this.responder = responder;
	}

	/** 지금 프로필로 새로 계산해 저장하고 돌려준다. 계산할 때마다 저장되므로 POST (회원별 최근 10회분 보관) */
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public ResRecommendationDTO recommend(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) @Size(max = 30) String category) {
		return responder.toResponse(userId(jwt), RecommendationService.fresh(recommendationService.recommend(userId(jwt), category)));
	}

	/** 다시 계산하지 않고 가장 최근 결과 (카테고리별, 빼면 전체). 없으면 404 */
	@GetMapping("/latest")
	public ResRecommendationDTO latest(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) @Size(max = 30) String category) {
		return responder.toResponse(userId(jwt), recommendationService.latest(userId(jwt), category));
	}

	/** 저장된 특정 결과 (본인 것만, 남의 것은 404) */
	@GetMapping("/{recommendationId}")
	public ResRecommendationDTO find(@AuthenticationPrincipal Jwt jwt, @PathVariable long recommendationId) {
		return responder.toResponse(userId(jwt), recommendationService.find(userId(jwt), recommendationId));
	}

	private static long userId(Jwt jwt) {
		return Long.parseLong(jwt.getSubject());
	}
}
