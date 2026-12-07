package com.aibeauty.api.compare.api.dto;

import java.time.Instant;
import java.util.List;

import com.aibeauty.api.compare.application.CompareListService;
import com.aibeauty.api.product.api.dto.ResProductCardDTO;

/**
 * 비교 목록 (FR-CMP-01).
 *
 * @param items 담은 순서대로 (비교 화면의 열 순서)
 * @param mixedCategory 카테고리가 다른 상품이 섞여 있으면 true. 화면이 안내 문구를 띄운다
 * @param maxItems 담을 수 있는 최대 개수
 */
public record ResCompareListDTO(List<Item> items, boolean mixedCategory, int maxItems) {

	public static ResCompareListDTO from(CompareListService.CompareList list) {
		return new ResCompareListDTO(list.items().stream().map(Item::from).toList(), list.mixedCategory(),
				CompareListService.MAX_ITEMS);
	}

	public record Item(ResProductCardDTO product, Instant addedAt) {

		static Item from(CompareListService.Item item) {
			return new Item(ResProductCardDTO.from(item.product()), item.addedAt());
		}
	}
}
