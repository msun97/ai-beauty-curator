package com.aibeauty.api.review.api.dto;

import jakarta.validation.constraints.NotNull;

/** 리뷰 숨김 여부 변경 (FR-ADM-05) */
public record ReqReviewVisibilityDTO(@NotNull(message = "숨김 여부를 골라 주세요.") Boolean hidden) {
}
