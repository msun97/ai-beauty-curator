package com.aibeauty.api.trend.api.dto;

import com.aibeauty.api.product.api.dto.ResProductCardDTO;

/** 상품 순위 항목. 궁합 배지는 로그인 사용자에게만 화면이 배지 API로 덧붙인다 */
public record ResTrendProductDTO(ResTrendRankDTO rank, ResProductCardDTO product) {
}
