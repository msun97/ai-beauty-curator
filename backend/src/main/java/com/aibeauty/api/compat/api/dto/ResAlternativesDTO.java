package com.aibeauty.api.compat.api.dto;

import java.util.List;

import com.aibeauty.api.product.api.dto.ResProductCardDTO;

/**
 * "비슷한 제품 중 잘 맞는 제품" (FR-REC-05). 같은 카테고리에서 "잘 맞아요"인 상품만 최대 3개.
 * 비어 있으면 화면은 영역을 숨긴다.
 */
public record ResAlternativesDTO(List<Item> items, String disclaimer) {

	public record Item(ResProductCardDTO product, ResCompatDTO.Badge badge, double score, String reason) {
	}
}
