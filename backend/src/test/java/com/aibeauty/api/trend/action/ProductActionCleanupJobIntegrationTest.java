package com.aibeauty.api.trend.action;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.aibeauty.api.TestcontainersConfiguration;

/** 행동 기록은 수집일로부터 1년(Asia/Seoul 기준)이 지나면 지운다 (개인정보 처리방침) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@ActiveProfiles("test")
class ProductActionCleanupJobIntegrationTest {

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	NamedParameterJdbcTemplate namedJdbc;

	@Test
	@DisplayName("1년이 지난 기록만 지우고, 1년이 안 된 기록은 남긴다")
	void deletesOnlyOlderThanOneYear() {
		Instant now = Instant.parse("2026-12-09T00:00:00Z");
		long ingredientId = jdbc.queryForObject(
				"INSERT INTO ingredients (standard_name, created_at, updated_at) VALUES (?, now(), now()) RETURNING id",
				Long.class, "정리 테스트 " + UUID.randomUUID());
		UUID actor = UUID.randomUUID();
		insert(actor, ingredientId, Instant.parse("2025-12-08T23:59:59Z"));   // 1년 + 1초 전 → 삭제
		insert(actor, ingredientId, Instant.parse("2025-12-09T00:00:01Z"));   // 1년이 안 됨 → 유지
		insert(actor, ingredientId, now.minusSeconds(60));                    // 최근 → 유지

		new ProductActionCleanupJob(namedJdbc, Clock.fixed(now, ZoneOffset.UTC)).deleteExpired();

		assertThat(jdbc.queryForObject("SELECT count(*) FROM product_actions WHERE actor_key = ?", Integer.class, actor))
			.isEqualTo(2);
		assertThat(jdbc.queryForObject("SELECT min(occurred_at) FROM product_actions WHERE actor_key = ?",
				Timestamp.class, actor).toInstant())
			.isEqualTo(Instant.parse("2025-12-09T00:00:01Z"));
	}

	private void insert(UUID actor, long ingredientId, Instant occurredAt) {
		jdbc.update("INSERT INTO product_actions (actor_key, ingredient_id, action_type, occurred_at) VALUES (?, ?, 'VIEW', ?)",
				actor, ingredientId, Timestamp.from(occurredAt));
	}
}
