package com.aibeauty.api.compare.api;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.compare.api.dto.ResCompareDTO;
import com.aibeauty.api.compare.application.CompareViewService;

/** 비교 화면 (FR-CMP-02). 비회원도 볼 수 있다 (비회원 비교 목록은 브라우저에 있다) */
@RestController
@RequestMapping("/api/compare")
public class CompareController {

	private final CompareViewService compareViewService;

	public CompareController(CompareViewService compareViewService) {
		this.compareViewService = compareViewService;
	}

	/** productIds=1,2,3 (1~3개, 중복 없이, 열 순서). 아니면 400. 로그인했으면 궁합 결과와 기피 성분 표시를 더한다 */
	@GetMapping
	public ResCompareDTO compare(@RequestParam List<Long> productIds, @AuthenticationPrincipal Jwt jwt) {
		Long userId = jwt == null ? null : Long.valueOf(jwt.getSubject());
		return ResCompareDTO.from(compareViewService.compare(productIds, userId));
	}
}
