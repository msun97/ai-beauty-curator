package com.aibeauty.api.profile.api.dto;

import java.time.Instant;
import java.util.List;

import com.aibeauty.api.profile.application.IngredientPreferenceService;
import com.aibeauty.api.profile.domain.PreferenceType;

/**
 * 선호·기피 성분 목록 (FR-PRF-02, 03). 각각 등록 순서대로, 최대 개수(limit)와 함께 내려 화면이 남은 개수를 보여줄 수 있게 한다.
 * standardName은 표준 성분명이라 별칭으로 찾아 등록했어도 표준명으로 보인다.
 */
public record ResIngredientPreferencesDTO(Group preferred, Group avoided) {

	public record Group(int limit, List<Item> items) {
	}

	public record Item(long ingredientId, String standardName, Instant createdAt) {
	}

	public static ResIngredientPreferencesDTO from(IngredientPreferenceService.Preferences preferences) {
		return new ResIngredientPreferencesDTO(group(PreferenceType.PREFERRED, preferences.preferred()),
				group(PreferenceType.AVOIDED, preferences.avoided()));
	}

	private static Group group(PreferenceType type, List<IngredientPreferenceService.Item> items) {
		return new Group(type.limit(),
				items.stream().map(i -> new Item(i.ingredientId(), i.standardName(), i.createdAt())).toList());
	}
}
