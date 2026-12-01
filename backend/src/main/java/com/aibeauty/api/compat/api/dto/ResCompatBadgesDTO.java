package com.aibeauty.api.compat.api.dto;

import java.util.List;
import java.util.Map;

import com.aibeauty.api.compat.domain.CompatResult;

/**
 * 목록 카드의 궁합 배지 (검색 결과·성분별 제품·트렌드 피드, FR-REC-01).
 * 요청한 상품 중 없거나 숨긴 상품은 빠진다 (화면은 그 카드에 배지를 붙이지 않는다).
 */
public record ResCompatBadgesDTO(List<Item> items) {

	/** @param reason 카드에 보여줄 핵심 이유 한 줄 */
	public record Item(long productId, ResCompatDTO.Badge badge, String reason) {
	}

	public static ResCompatBadgesDTO from(Map<Long, CompatResult> results) {
		return new ResCompatBadgesDTO(results.values().stream()
			.map(r -> new Item(r.productId(), ResCompatDTO.badge(r), r.reason()))
			.toList());
	}
}
