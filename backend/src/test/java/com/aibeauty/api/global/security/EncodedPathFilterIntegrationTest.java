package com.aibeauty.api.global.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.global.mail.AuthMailSender;

/**
 * 경로 일부를 퍼센트 인코딩해 보내도(/%61pi/..., /api/auth/logi%6E) CSRF 헤더 검사와 요청 횟수 제한을 건너뛰지 못한다.
 * 필터가 인코딩된 원문 경로로 비교하면 컨트롤러에는 도달하면서 필터만 빠져나간다 (RequestPaths).
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = { "app.rate-limit.trusted-proxies=1", "app.rate-limit.rules.login-ip.limit=3" })
class EncodedPathFilterIntegrationTest {

	@Autowired
	MockMvc mockMvc;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("인코딩한 경로로 보내도 CSRF 헤더가 없으면 403 CSRF_HEADER_MISSING")
	void csrfHeaderRequiredOnEncodedPath() throws Exception {
		for (String path : new String[] { "/%61pi/auth/login", "/api/%61uth/login", "/api/users/me/withdrawa%6C" }) {
			mockMvc.perform(post(URI.create(path)).contentType(MediaType.APPLICATION_JSON)
				.content(loginBody()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("CSRF_HEADER_MISSING"));
		}
	}

	@Test
	@DisplayName("인코딩한 로그인 경로도 같은 IP 제한에 함께 센다 (4번째 429)")
	void rateLimitAppliesToEncodedPath() throws Exception {
		String ip = "198.19.7." + (System.nanoTime() % 200 + 1);
		String[] paths = { "/api/auth/login", "/api/auth/logi%6E", "/%61pi/auth/login" };
		for (String path : paths) {
			mockMvc.perform(withHeaders(path, ip)).andExpect(status().isUnauthorized());
		}
		mockMvc.perform(withHeaders("/api/auth/l%6Fgin", ip))
			.andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"));
	}

	private MockHttpServletRequestBuilder withHeaders(String path, String ip) {
		return post(URI.create(path)).contentType(MediaType.APPLICATION_JSON)
			.header("X-Requested-With", "fetch")
			.header("X-Forwarded-For", ip)
			.content(loginBody());
	}

	private static String loginBody() {
		return "{\"email\":\"enc-" + UUID.randomUUID() + "@example.com\",\"password\":\"wrong12345\"}";
	}
}
