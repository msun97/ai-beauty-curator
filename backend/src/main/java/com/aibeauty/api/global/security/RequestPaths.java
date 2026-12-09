package com.aibeauty.api.global.security;

import org.springframework.web.util.UrlPathHelper;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 필터에서 경로를 비교할 때 쓰는 요청 경로.
 *
 * <p>getRequestURI()는 퍼센트 인코딩을 풀지 않은 원문이라 "/%61pi/auth/login"처럼 보내면 "/api/"로 시작하지 않는 것으로 보인다.
 * 그런데 Spring MVC는 디코딩한 경로로 컨트롤러를 고르므로, 원문으로 비교하는 필터(CSRF 헤더 검사, 요청 횟수 제한)만
 * 건너뛰고 같은 API에 도달할 수 있다. 컨트롤러 매핑과 같은 기준이 되도록 디코딩하고 세미콜론 파라미터를 뗀 경로를 쓴다.
 */
public final class RequestPaths {

	private static final UrlPathHelper HELPER = UrlPathHelper.defaultInstance;

	private RequestPaths() {
	}

	/** 컨텍스트 경로를 뺀, 디코딩된 요청 경로 (예: /api/auth/login) */
	public static String of(HttpServletRequest request) {
		return HELPER.getPathWithinApplication(request);
	}
}
