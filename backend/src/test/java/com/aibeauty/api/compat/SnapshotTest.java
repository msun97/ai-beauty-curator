package com.aibeauty.api.compat;

import static com.aibeauty.api.compat.CompatibilityScorerTest.CALMING_SERUM;
import static com.aibeauty.api.compat.CompatibilityScorerTest.JISU;
import static com.aibeauty.api.compat.CompatibilityScorerTest.V1;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.aibeauty.api.compat.application.BreakdownSnapshot;
import com.aibeauty.api.compat.application.ProfileSnapshot;
import com.aibeauty.api.compat.domain.CompatResult;
import com.aibeauty.api.compat.domain.CompatibilityScorer;

import tools.jackson.databind.json.JsonMapper;

/** 추천 결과 저장 형식 (JSON 왕복) */
class SnapshotTest {

	static final JsonMapper JSON = JsonMapper.builder().build();

	@Test
	@DisplayName("프로필 사본: JSON으로 저장했다 읽어도 같은 프로필(순서 포함)이고, 다시 계산하면 같은 결과")
	void profileRoundTrip() {
		ProfileSnapshot snapshot = ProfileSnapshot.from(JISU);
		ProfileSnapshot read = JSON.readValue(JSON.writeValueAsString(snapshot), ProfileSnapshot.class);

		assertThat(read).isEqualTo(snapshot);
		assertThat(read.toProfile()).isEqualTo(JISU);
		assertThat(read.toProfile().avoided().keySet()).containsExactlyElementsOf(JISU.avoided().keySet());
		assertThat(CompatibilityScorer.score(V1, read.toProfile(), CALMING_SERUM))
			.isEqualTo(CompatibilityScorer.score(V1, JISU, CALMING_SERUM));
	}

	@Test
	@DisplayName("근거: 핵심 이유·항목별 점수·문구·안내를 JSON으로 저장했다 그대로 읽는다")
	void breakdownRoundTrip() {
		CompatResult result = CompatibilityScorer.score(V1, JISU, CALMING_SERUM);
		BreakdownSnapshot snapshot = BreakdownSnapshot.from(result);
		BreakdownSnapshot read = JSON.readValue(JSON.writeValueAsString(snapshot), BreakdownSnapshot.class);

		assertThat(read).isEqualTo(snapshot);
		assertThat(read.reason()).isEqualTo(result.reason());
		assertThat(read.factors()).hasSize(5);
		assertThat(read.schemaVersion()).isEqualTo(1);
	}
}
