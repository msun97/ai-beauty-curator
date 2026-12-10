package com.aibeauty.api.trend.admin.dto;

import java.util.List;

import com.aibeauty.api.trend.admin.TrendKeywordAdminService.Command;
import com.aibeauty.api.trend.admin.TrendKeywordAdminService.TargetType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 트렌드 키워드 그룹 등록·수정 (FR-ADM-09).
 *
 * @param keywords 이 대상을 찾을 때 쓰는 검색어 (동의어 포함). 데이터랩 한 그룹에 최대 5개까지 보낸다
 * @param excludeKeywords 검색어 중 수집 요청에서 뺄 단어 (다른 뜻으로 많이 쓰이는 검색어 등)
 */
public record ReqTrendKeywordDTO(
		@NotNull(message = "대상 종류를 골라 주세요.") TargetType targetType,
		@NotNull(message = "대상을 골라 주세요.") @Positive Long targetId,
		@NotBlank(message = "그룹 이름을 입력해 주세요.") @Size(max = 100, message = "그룹 이름은 100자까지 입력할 수 있어요.") String groupName,
		@NotEmpty(message = "검색어를 하나 이상 입력해 주세요.") @Size(max = 5, message = "검색어는 5개까지 입력할 수 있어요.")
		List<@NotBlank(message = "빈 검색어가 있어요.") @Size(max = 50, message = "검색어는 50자까지 입력할 수 있어요.") String> keywords,
		@Size(max = 20, message = "제외어는 20개까지 입력할 수 있어요.")
		List<@NotBlank(message = "빈 제외어가 있어요.") @Size(max = 50, message = "제외어는 50자까지 입력할 수 있어요.") String> excludeKeywords,
		boolean active) {

	public Command toCommand() {
		return new Command(targetType, targetId, groupName, keywords,
				excludeKeywords == null ? List.of() : excludeKeywords, active);
	}
}
