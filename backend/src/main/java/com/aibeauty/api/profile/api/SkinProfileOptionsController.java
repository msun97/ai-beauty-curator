package com.aibeauty.api.profile.api;

import java.time.Duration;
import java.util.Arrays;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.product.domain.CategoryRepository;
import com.aibeauty.api.product.domain.SkinConcernRepository;
import com.aibeauty.api.product.domain.SkinType;
import com.aibeauty.api.profile.api.dto.ResSkinProfileOptionsDTO;
import com.aibeauty.api.profile.api.dto.ResSkinProfileOptionsDTO.CategoryOption;
import com.aibeauty.api.profile.api.dto.ResSkinProfileOptionsDTO.ConcernOption;
import com.aibeauty.api.profile.api.dto.ResSkinProfileOptionsDTO.Limits;
import com.aibeauty.api.profile.api.dto.ResSkinProfileOptionsDTO.Sensitivity;
import com.aibeauty.api.profile.api.dto.ResSkinProfileOptionsDTO.SkinTypeOption;
import com.aibeauty.api.profile.domain.SkinProfileRules;

/**
 * 피부 프로필 입력 선택지 (4주차, FR-PRF-01). 기준 코드는 마이그레이션으로만 바뀌므로 짧게 캐시해도 된다.
 */
@RestController
public class SkinProfileOptionsController {

	private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofHours(1)).cachePublic();

	private final SkinConcernRepository skinConcernRepository;
	private final CategoryRepository categoryRepository;

	public SkinProfileOptionsController(SkinConcernRepository skinConcernRepository,
			CategoryRepository categoryRepository) {
		this.skinConcernRepository = skinConcernRepository;
		this.categoryRepository = categoryRepository;
	}

	@GetMapping("/api/skin-profile/options")
	@Transactional(readOnly = true)
	public ResponseEntity<ResSkinProfileOptionsDTO> options() {
		ResSkinProfileOptionsDTO body = new ResSkinProfileOptionsDTO(
				Arrays.stream(SkinType.values())
					.map(type -> new SkinTypeOption(type.name(), type.label(), type.description()))
					.toList(),
				new Sensitivity(SkinProfileRules.SENSITIVE_DESCRIPTION),
				skinConcernRepository.findAllByOrderByDisplayOrder()
					.stream()
					.map(c -> new ConcernOption(c.getCode(), c.getName(), c.getDescription()))
					.toList(),
				categoryRepository.findAllByOrderByDisplayOrder()
					.stream()
					.map(c -> new CategoryOption(c.getCode(), c.getName()))
					.toList(),
				new Limits(SkinProfileRules.MAX_CONCERNS, SkinProfileRules.MAX_AVOIDED_INGREDIENTS,
						SkinProfileRules.MAX_PREFERRED_INGREDIENTS, SkinProfileRules.MAX_BUDGET));
		return ResponseEntity.ok().cacheControl(CACHE).body(body);
	}
}
