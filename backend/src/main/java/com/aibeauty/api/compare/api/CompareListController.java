package com.aibeauty.api.compare.api;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.aibeauty.api.compare.api.dto.ReqCompareMergeDTO;
import com.aibeauty.api.compare.api.dto.ResCompareListDTO;
import com.aibeauty.api.compare.api.dto.ResCompareMergeDTO;
import com.aibeauty.api.compare.application.CompareListService;

import jakarta.validation.Valid;

/** 회원의 비교 목록 (FR-CMP-01). 본인 것만 다룬다 (경로에 회원 ID 없음) */
@RestController
@RequestMapping("/api/users/me/compare-items")
public class CompareListController {

	private final CompareListService compareListService;

	public CompareListController(CompareListService compareListService) {
		this.compareListService = compareListService;
	}

	/** 담은 순서대로 */
	@GetMapping
	public ResCompareListDTO list(@AuthenticationPrincipal Jwt jwt) {
		return ResCompareListDTO.from(compareListService.list(userId(jwt)));
	}

	/** 담기. 이미 있으면 그대로. 없거나 숨긴 상품이면 404, 이미 3개면 409. 담은 뒤의 목록을 준다 */
	@PutMapping("/{productId}")
	public ResCompareListDTO add(@AuthenticationPrincipal Jwt jwt, @PathVariable long productId) {
		return ResCompareListDTO.from(compareListService.add(userId(jwt), productId));
	}

	/** 로그인 직후 비회원 목록 옮기기. 계정 목록이 먼저이고 남은 자리만 채운다 */
	@PostMapping("/merge")
	public ResCompareMergeDTO merge(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReqCompareMergeDTO request) {
		return ResCompareMergeDTO.from(compareListService.merge(userId(jwt), request.productIds()));
	}

	/** 빼기. 없어도 204 */
	@DeleteMapping("/{productId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable long productId) {
		compareListService.remove(userId(jwt), productId);
	}

	private static long userId(Jwt jwt) {
		return Long.parseLong(jwt.getSubject());
	}
}
