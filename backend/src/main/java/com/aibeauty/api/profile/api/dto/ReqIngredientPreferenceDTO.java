package com.aibeauty.api.profile.api.dto;

import com.aibeauty.api.profile.domain.PreferenceType;

import jakarta.validation.constraints.NotNull;

/** 선호·기피 성분 등록 (FR-PRF-02, 03). type: PREFERRED | AVOIDED */
public record ReqIngredientPreferenceDTO(@NotNull(message = "선호 또는 기피를 골라 주세요.") PreferenceType type) {
}
