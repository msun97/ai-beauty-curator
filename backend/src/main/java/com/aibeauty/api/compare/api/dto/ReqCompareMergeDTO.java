package com.aibeauty.api.compare.api.dto;

import java.util.List;

import com.aibeauty.api.compare.application.CompareListService;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** @param productIds 브라우저에 있던 비회원 비교 목록 (담은 순서대로, 최대 3개) */
public record ReqCompareMergeDTO(@NotNull @Size(max = CompareListService.MAX_ITEMS) List<@NotNull Long> productIds) {
}
