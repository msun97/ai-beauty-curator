package com.aibeauty.api.compat.api;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.compat.api.dto.ResAlternativesDTO;
import com.aibeauty.api.compat.api.dto.ResCompatBadgesDTO;
import com.aibeauty.api.compat.api.dto.ResCompatDTO;
import com.aibeauty.api.compat.api.dto.ResRecommendationDTO;
import com.aibeauty.api.compat.application.CompatService;
import com.aibeauty.api.compat.domain.CompatResult;
import com.aibeauty.api.product.api.dto.ResProductCardDTO;
import com.aibeauty.api.product.application.ProductCard;
import com.aibeauty.api.product.application.ProductCardQuery;

/**
 * 내 피부와의 궁합 (FR-REC-01·02·05). 저장하지 않고 요청마다 계산한다.
 * 피부 정보 동의를 철회했으면 403 SKIN_DATA_CONSENT_REQUIRED, 피부 프로필이 없으면 404 SKIN_PROFILE_NOT_FOUND.
 * 비회원은 부르지 않는다 (화면이 "내 피부와 궁합 보기"를 보여준다).
 */
@RestController
@RequestMapping("/api/users/me/compat")
public class CompatController {

	private final CompatService compatService;
	private final ProductCardQuery productCardQuery;

	public CompatController(CompatService compatService, ProductCardQuery productCardQuery) {
		this.compatService = compatService;
		this.productCardQuery = productCardQuery;
	}

	/** 상품 상세의 궁합 박스와 근거. 기피 성분이 있으면 어떤 이름으로 들어 있는지도 알려준다 */
	@GetMapping("/products/{productId}")
	public ResCompatDTO product(@AuthenticationPrincipal Jwt jwt, @PathVariable long productId) {
		return ResCompatDTO.from(compatService.forProduct(userId(jwt), productId));
	}

	/** 목록 카드의 배지 (productIds=1,2,3 · 1~50개). 없거나 숨긴 상품은 빠진다 */
	@GetMapping("/badges")
	public ResCompatBadgesDTO badges(@AuthenticationPrincipal Jwt jwt, @RequestParam List<Long> productIds) {
		return ResCompatBadgesDTO.from(compatService.badges(userId(jwt), productIds.stream().distinct().toList()));
	}

	/** "비슷한 제품 중 잘 맞는 제품" (같은 카테고리, 잘 맞아요만 최대 3개) */
	@GetMapping("/products/{productId}/alternatives")
	public ResAlternativesDTO alternatives(@AuthenticationPrincipal Jwt jwt, @PathVariable long productId) {
		List<CompatResult> results = compatService.alternatives(userId(jwt), productId);
		Map<Long, ProductCard> cards = productCardQuery.findByIds(results.stream().map(CompatResult::productId).toList());
		List<ResAlternativesDTO.Item> items = results.stream()
			.map(r -> {
				ProductCard card = cards.get(r.productId());
				return card == null ? null
						: new ResAlternativesDTO.Item(ResProductCardDTO.from(card),
								new ResCompatDTO.Badge(r.badge().name(), r.badge().label()), r.totalScore(), r.reason());
			})
			.filter(Objects::nonNull)
			.toList();
		return new ResAlternativesDTO(items, ResRecommendationDTO.DISCLAIMER);
	}

	private static long userId(Jwt jwt) {
		return Long.parseLong(jwt.getSubject());
	}
}
