package com.aibeauty.api.trend.admin.dto;

import com.aibeauty.api.trend.admin.TrendKeywordAdminService.Target;

/** 키워드 그룹 대상 검색 결과 (상품: "브랜드 상품명", 성분: 표준명) */
public record ResTrendTargetDTO(long id, String name) {

	public static ResTrendTargetDTO from(Target target) {
		return new ResTrendTargetDTO(target.id(), target.name());
	}
}
