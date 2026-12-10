package com.aibeauty.api.product.api.dto;

import java.util.List;

import com.aibeauty.api.product.application.ProductAdminService.Option;
import com.aibeauty.api.product.application.ProductAdminService.Options;

/** 상품 등록 화면의 선택지: 카테고리, 피부 타입, 피부 고민 */
public record ResAdminProductOptionsDTO(List<OptionDTO> categories, List<OptionDTO> skinTypes,
		List<OptionDTO> concerns) {

	public record OptionDTO(String code, String name) {

		static List<OptionDTO> from(List<Option> options) {
			return options.stream().map(o -> new OptionDTO(o.code(), o.name())).toList();
		}
	}

	public static ResAdminProductOptionsDTO from(Options options) {
		return new ResAdminProductOptionsDTO(OptionDTO.from(options.categories()), OptionDTO.from(options.skinTypes()),
				OptionDTO.from(options.concerns()));
	}
}
