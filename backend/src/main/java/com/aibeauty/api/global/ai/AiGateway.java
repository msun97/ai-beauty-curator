package com.aibeauty.api.global.ai;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.aibeauty.api.global.ai.LlmClient.LlmRequest;
import com.aibeauty.api.global.ai.LlmClient.LlmResponse;

/**
 * 모든 AI 호출이 지나는 곳. 호출마다 비용을 기록하고(FR-ADM-07), 이번 달 비용이 상한을 넘으면 호출하지 않는다 (NFR-AI-04).
 * <p>
 * 호출 한 번만 맡는다. 재시도는 호출한 분석 작업이 {@link #maxAttempts()} 안에서 정한다 (일부 리뷰만 실패하면 그 리뷰만 다시 보내기 위해).
 */
@Component
public class AiGateway {

	private static final Logger log = LoggerFactory.getLogger(AiGateway.class);
	private static final ZoneId SERVICE_ZONE = ZoneId.of("Asia/Seoul");
	private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

	/** ai_usage_logs.job_type */
	public enum JobType {
		REVIEW_ANALYSIS, SUMMARY
	}

	private final LlmClient client;
	private final AiProperties properties;
	private final JdbcTemplate jdbc;
	private final Clock clock;

	public AiGateway(LlmClient client, AiProperties properties, JdbcTemplate jdbc, Clock clock) {
		this.client = client;
		this.properties = properties;
		this.jdbc = jdbc;
		this.clock = clock;
	}

	public int maxAttempts() {
		return properties.maxAttempts();
	}

	/** 분석 결과에 남길 모델 이름 (응답이 없을 때) */
	public String configuredModel() {
		return properties.model();
	}

	/**
	 * @throws LlmException 호출 실패, AI 꺼짐, 비용 상한 초과
	 */
	public LlmResponse call(JobType job, LlmRequest request) {
		if (properties.provider() == AiProperties.Provider.DISABLED) {
			throw LlmException.unavailable("AI 분석이 꺼져 있음 (app.ai.provider=disabled)", null);
		}
		BigDecimal spent = monthToDateCost();
		if (spent.compareTo(properties.monthlyBudgetUsd()) >= 0) {
			log.warn("AI 월 비용 상한 초과로 호출하지 않음: job={}, spent={} USD, budget={} USD", job, spent,
					properties.monthlyBudgetUsd());
			throw LlmException.unavailable("이번 달 AI 비용 상한 초과", null);
		}
		LlmResponse response;
		try {
			response = client.complete(request);
		}
		catch (LlmException e) {
			record(job, properties.model(), 0, 0, "FAILED");
			throw e;
		}
		catch (RuntimeException e) {
			record(job, properties.model(), 0, 0, "FAILED");
			throw new LlmException("AI 호출 중 알 수 없는 오류", true, e);
		}
		record(job, response.model(), response.inputTokens(), response.outputTokens(), "SUCCESS");
		return response;
	}

	/** 이번 달(서비스 시간대) 기록된 비용 합계 */
	public BigDecimal monthToDateCost() {
		Instant monthStart = LocalDate.now(clock.withZone(SERVICE_ZONE))
			.withDayOfMonth(1)
			.atStartOfDay(SERVICE_ZONE)
			.toInstant();
		BigDecimal sum = jdbc.queryForObject("SELECT COALESCE(SUM(cost_usd), 0) FROM ai_usage_logs WHERE created_at >= ?",
				BigDecimal.class, Timestamp.from(monthStart));
		return sum == null ? BigDecimal.ZERO : sum;
	}

	BigDecimal cost(String model, long inputTokens, long outputTokens) {
		AiProperties.Price price = properties.prices().get(model);
		if (price == null) {
			price = properties.prices()
				.values()
				.stream()
				.max(Comparator.comparing(AiProperties.Price::output))
				.orElse(null);
			log.warn("가격표에 없는 모델의 비용을 가장 비싼 가격으로 계산: model={}", model);
		}
		if (price == null) {
			return BigDecimal.ZERO;
		}
		return price.input()
			.multiply(BigDecimal.valueOf(inputTokens))
			.add(price.output().multiply(BigDecimal.valueOf(outputTokens)))
			.divide(MILLION, 6, RoundingMode.HALF_UP);
	}

	private void record(JobType job, String model, long inputTokens, long outputTokens, String status) {
		jdbc.update(
				"INSERT INTO ai_usage_logs (job_type, model_name, input_tokens, output_tokens, cost_usd, status, created_at) "
						+ "VALUES (?, ?, ?, ?, ?, ?, ?)",
				job.name(), model, Math.toIntExact(inputTokens), Math.toIntExact(outputTokens),
				cost(model, inputTokens, outputTokens), status, Timestamp.from(clock.instant()));
	}
}
