package com.aibeauty.api.trend.collection;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * 네이버 데이터랩 검색어 트렌드 API (주간). 키는 헤더로만 보내고 로그·예외 메시지에 남기지 않는다.
 * 서버 오류(5xx)·호출 한도 초과(429)·네트워크 오류는 대기 시간을 늘려 가며 다시 시도하고, 그 밖의 4xx는 바로 실패한다.
 */
@Component
public class NaverDataLabClient implements DataLabClient {

	private static final Logger log = LoggerFactory.getLogger(NaverDataLabClient.class);

	record Body(String startDate, String endDate, String timeUnit, List<KeywordGroup> keywordGroups) {
	}

	record KeywordGroup(String groupName, List<String> keywords) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record Response(List<Result> results) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record Result(String title, List<Data> data) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record Data(String period, BigDecimal ratio) {
	}

	private final TrendCollectionProperties properties;
	private final JsonMapper jsonMapper;
	private final RestClient restClient;

	@Autowired
	public NaverDataLabClient(TrendCollectionProperties properties, JsonMapper jsonMapper) {
		this(properties, jsonMapper, RestClient.builder().requestFactory(requestFactory()));
	}

	/** 테스트에서 가짜 서버를 붙일 수 있도록 빌더를 받는다 */
	NaverDataLabClient(TrendCollectionProperties properties, JsonMapper jsonMapper, RestClient.Builder builder) {
		this.properties = properties;
		this.jsonMapper = jsonMapper;
		this.restClient = builder.build();
	}

	private static JdkClientHttpRequestFactory requestFactory() {
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
		factory.setReadTimeout(Duration.ofSeconds(30));
		return factory;
	}

	@Override
	public Map<String, List<Point>> fetch(Request request) {
		String body = jsonMapper.writeValueAsString(new Body(request.startDate().toString(), request.endDate().toString(),
				"week", request.groups().stream().map(g -> new KeywordGroup(g.name(), g.keywords())).toList()));
		DataLabException last = null;
		for (int attempt = 1; attempt <= properties.maxAttempts(); attempt++) {
			try {
				return parse(send(body));
			} catch (DataLabException e) {
				if (!e.retryable()) {
					throw e;
				}
				last = e;
			}
			log.warn("검색어 트렌드 요청 실패 ({}/{}): {}", attempt, properties.maxAttempts(), last.getMessage());
			if (attempt < properties.maxAttempts()) {
				sleep(properties.retryBackoff().multipliedBy(attempt));
			}
		}
		throw last;
	}

	private String send(String body) {
		try {
			return restClient.post()
				.uri(properties.baseUrl())
				.header("X-Naver-Client-Id", properties.clientId())
				.header("X-Naver-Client-Secret", properties.clientSecret())
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.body(String.class);
		} catch (RestClientResponseException e) {
			int status = e.getStatusCode().value();
			throw new DataLabException("HTTP " + status + " " + abbreviate(e.getResponseBodyAsString()),
					status == 429 || status >= 500);
		} catch (ResourceAccessException e) {
			throw new DataLabException("네트워크 오류: " + e.getClass().getSimpleName(), true);
		}
	}

	Map<String, List<Point>> parse(String rawJson) {
		Response response;
		try {
			response = rawJson == null ? null : jsonMapper.readValue(rawJson, Response.class);
		} catch (JacksonException e) {
			throw new DataLabException("예상하지 못한 응답: " + abbreviate(rawJson), false);
		}
		if (response == null || response.results() == null) {
			throw new DataLabException("예상하지 못한 응답: " + abbreviate(rawJson), false);
		}
		Map<String, List<Point>> points = new LinkedHashMap<>();
		for (Result result : response.results()) {
			List<Data> data = result.data() == null ? List.of() : result.data();
			points.put(result.title(),
					data.stream().map(d -> new Point(LocalDate.parse(d.period()), d.ratio())).toList());
		}
		return points;
	}

	private static String abbreviate(String value) {
		if (value == null) {
			return "";
		}
		String oneLine = value.replaceAll("\s+", " ").strip();
		return oneLine.length() <= 200 ? oneLine : oneLine.substring(0, 200) + "…";
	}

	private static void sleep(Duration duration) {
		if (duration.isZero()) {
			return;
		}
		try {
			Thread.sleep(duration);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new DataLabException("요청이 중단되었습니다", false);
		}
	}
}
