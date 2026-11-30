package com.aibeauty.api.compat.application;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.aibeauty.api.compat.domain.ScoringProfile;
import com.aibeauty.api.product.domain.SkinType;

/**
 * 추천 결과에 저장하는 프로필 사본 (recommendations.profile_snapshot, FR-REC-07).
 * 이름까지 함께 저장해, 나중에 성분·고민 이름이 바뀌어도 당시 근거를 그대로 보여줄 수 있다.
 * 형식이 바뀌면 schemaVersion을 올리고 옛 형식도 읽을 수 있게 한다.
 */
public record ProfileSnapshot(
		int schemaVersion,
		String skinType,
		boolean sensitive,
		List<Named<String>> concerns,
		Integer budgetMin,
		Integer budgetMax,
		List<Named<Long>> preferred,
		List<Named<Long>> avoided) {

	public static final int CURRENT_VERSION = 1;

	/** 코드(또는 ID)와 이름 */
	public record Named<K>(K key, String name) {
	}

	public static ProfileSnapshot from(ScoringProfile profile) {
		return new ProfileSnapshot(CURRENT_VERSION, profile.skinType().name(), profile.sensitive(), named(profile.concerns()),
				profile.budgetMin(), profile.budgetMax(), named(profile.preferred()), named(profile.avoided()));
	}

	/** 계산기에 다시 넣을 수 있는 프로필 (재현 확인용). 순서를 지킨다 */
	public ScoringProfile toProfile() {
		if (schemaVersion != CURRENT_VERSION) {
			throw new IllegalStateException("알 수 없는 프로필 사본 형식: " + schemaVersion);
		}
		return new ScoringProfile(SkinType.valueOf(skinType), sensitive, toMap(concerns), budgetMin, budgetMax,
				toMap(preferred), toMap(avoided));
	}

	private static <K> List<Named<K>> named(Map<K, String> map) {
		return map.entrySet().stream().map(e -> new Named<>(e.getKey(), e.getValue())).toList();
	}

	private static <K> Map<K, String> toMap(List<Named<K>> list) {
		Map<K, String> map = new LinkedHashMap<>();
		list.forEach(n -> map.put(n.key(), n.name()));
		return map;
	}
}
