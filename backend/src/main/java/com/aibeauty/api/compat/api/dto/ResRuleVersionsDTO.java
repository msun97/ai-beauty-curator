package com.aibeauty.api.compat.api.dto;

import java.time.Instant;
import java.util.List;

import com.aibeauty.api.compat.application.RuleVersion;

/** 규칙 버전 목록 (최근에 만든 버전부터, FR-ADM-08) */
public record ResRuleVersionsDTO(List<Item> items) {

	/** @param recommendationCount 이 버전으로 계산된 추천 수 (보관 중인 것만) */
	public record Item(long id, String version, boolean active, String changeNote, Long createdBy, Instant createdAt,
			long recommendationCount) {
	}

	public static ResRuleVersionsDTO from(List<RuleVersion> versions) {
		return new ResRuleVersionsDTO(versions.stream()
			.map(v -> new Item(v.id(), v.version(), v.active(), v.changeNote(), v.createdBy(), v.createdAt(),
					v.recommendationCount()))
			.toList());
	}
}
