package com.aibeauty.api.trend.collection;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 외부 관심도 수집 설정 (app.trend.collection, FR-TRD-06).
 *
 * @param clientId 네이버 개발자센터 애플리케이션 Client ID. 저장소에 올리지 않고 환경 변수(NAVER_CLIENT_ID)나 backend/.env.local로 넣는다
 * @param clientSecret Client Secret (NAVER_CLIENT_SECRET). 로그와 예외 메시지에 남기지 않는다
 * @param baseUrl 데이터랩 검색어 트렌드 API 주소
 * @param weeks 한 번에 받을 기간 (꽉 찬 주 수)
 * @param groupsPerRequest 요청 하나에 넣는 키워드 그룹 수 (기준 키워드 포함, API 최대 5)
 * @param keywordsPerGroup 그룹 하나에 보내는 검색어 수 (문서마다 5와 20으로 달라 작은 값으로 둔다)
 * @param maxAttempts 요청 하나의 최대 시도 횟수 (첫 시도 포함)
 * @param retryBackoff 재시도 대기 시간 (시도할 때마다 이만큼씩 늘어남)
 */
@ConfigurationProperties(prefix = "app.trend.collection")
public record TrendCollectionProperties(
		String clientId,
		String clientSecret,
		String baseUrl,
		int weeks,
		int groupsPerRequest,
		int keywordsPerGroup,
		int maxAttempts,
		Duration retryBackoff) {

	public static final int MAX_GROUPS_PER_REQUEST = 5;

	public TrendCollectionProperties {
		if (baseUrl == null || baseUrl.isBlank()) {
			baseUrl = "https://openapi.naver.com/v1/datalab/search";
		}
		if (weeks <= 1) {
			weeks = 8;
		}
		if (groupsPerRequest < 2 || groupsPerRequest > MAX_GROUPS_PER_REQUEST) {
			groupsPerRequest = MAX_GROUPS_PER_REQUEST;
		}
		if (keywordsPerGroup <= 0) {
			keywordsPerGroup = 5;
		}
		if (maxAttempts <= 0) {
			maxAttempts = 3;
		}
		if (retryBackoff == null) {
			retryBackoff = Duration.ofSeconds(2);
		}
	}

	public boolean hasCredentials() {
		return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
	}

	/** 요청 하나에 넣는 대상 그룹 수 (기준 키워드 1개를 뺀 수) */
	public int targetsPerRequest() {
		return groupsPerRequest - 1;
	}
}
