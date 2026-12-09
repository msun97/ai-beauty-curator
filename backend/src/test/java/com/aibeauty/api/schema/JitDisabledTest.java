package com.aibeauty.api.schema;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.aibeauty.api.TestcontainersConfiguration;

/**
 * 앱이 쓰는 DB 연결은 PostgreSQL JIT가 꺼져 있다 (application.yml connection-init-sql, NFR-PERF-01).
 * 켜져 있으면 흔한 두 글자 자동완성에서 JIT 컴파일에만 수백 ms가 들어 p95 기준을 넘는다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
class JitDisabledTest {

	@Autowired
	JdbcTemplate jdbc;

	@Test
	@DisplayName("앱이 쓰는 연결은 JIT가 꺼져 있다")
	void appConnectionHasJitOff() {
		assertThat(jdbc.queryForObject("SHOW jit", String.class)).isEqualTo("off");
	}
}
