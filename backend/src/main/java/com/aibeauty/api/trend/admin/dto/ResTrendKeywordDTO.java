package com.aibeauty.api.trend.admin.dto;

import java.time.Instant;
import java.util.List;

import com.aibeauty.api.trend.admin.TrendKeywordAdminService.Group;
import com.aibeauty.api.trend.admin.TrendKeywordAdminService.TargetType;

/** 트렌드 키워드 그룹. 기준 그룹(anchor)은 대상이 없고 고칠 수 없다 */
public record ResTrendKeywordDTO(long id, boolean anchor, TargetType targetType, Long targetId, String targetName,
		String groupName, List<String> keywords, List<String> excludeKeywords, boolean active, Instant updatedAt) {

	public static ResTrendKeywordDTO from(Group group) {
		return new ResTrendKeywordDTO(group.id(), group.anchor(), group.targetType(), group.targetId(),
				group.targetName(), group.groupName(), group.keywords(), group.excludeKeywords(), group.active(),
				group.updatedAt());
	}
}
