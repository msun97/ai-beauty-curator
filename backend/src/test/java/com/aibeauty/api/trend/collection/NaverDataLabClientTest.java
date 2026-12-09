package com.aibeauty.api.trend.collection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.aibeauty.api.trend.collection.DataLabClient.DataLabException;
import com.aibeauty.api.trend.collection.DataLabClient.Group;
import com.aibeauty.api.trend.collection.DataLabClient.Point;
import com.aibeauty.api.trend.collection.DataLabClient.Request;

import tools.jackson.databind.json.JsonMapper;

class NaverDataLabClientTest {

	static final String URL = "https://datalab.test/v1/datalab/search";
	static final String SECRET = "secret-value-never-logged";

	static final Request REQUEST = new Request(LocalDate.of(2026, 10, 5), LocalDate.of(2026, 11, 29),
			List.of(new Group("anchor", List.of("화장품")), new Group("12", List.of("레티놀", "retinol"))));

	static final String OK_BODY = """
			{"startDate":"2026-10-05","endDate":"2026-11-29","timeUnit":"week","results":[
			  {"title":"anchor","keywords":["화장품"],"data":[{"period":"2026-10-05","ratio":100},{"period":"2026-10-12","ratio":80.5}]},
			  {"title":"12","keywords":["레티놀","retinol"],"data":[{"period":"2026-10-05","ratio":10.25}]}
			]}
			""";

	MockRestServiceServer server;
	NaverDataLabClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		TrendCollectionProperties properties = new TrendCollectionProperties("client-id", SECRET, URL, 8, 5, 5, 3,
				Duration.ZERO);
		client = new NaverDataLabClient(properties, JsonMapper.builder().build(), builder);
	}

	@Test
	@DisplayName("키는 헤더로 보내고, 주간 단위로 그룹을 요청해 그룹 이름별 값으로 돌려준다")
	void fetchesWeeklyRatios() {
		server.expect(once(), requestTo(URL))
			.andExpect(method(HttpMethod.POST))
			.andExpect(header("X-Naver-Client-Id", "client-id"))
			.andExpect(header("X-Naver-Client-Secret", SECRET))
			.andExpect(content().json("""
					{"startDate":"2026-10-05","endDate":"2026-11-29","timeUnit":"week","keywordGroups":[
					  {"groupName":"anchor","keywords":["화장품"]},{"groupName":"12","keywords":["레티놀","retinol"]}]}
					""", org.springframework.test.json.JsonCompareMode.STRICT))
			.andRespond(withSuccess(OK_BODY, MediaType.APPLICATION_JSON));

		Map<String, List<Point>> points = client.fetch(REQUEST);

		assertThat(points.get("anchor")).containsExactly(new Point(LocalDate.of(2026, 10, 5), new BigDecimal("100")),
				new Point(LocalDate.of(2026, 10, 12), new BigDecimal("80.5")));
		assertThat(points.get("12")).containsExactly(new Point(LocalDate.of(2026, 10, 5), new BigDecimal("10.25")));
		server.verify();
	}

	@Test
	@DisplayName("서버 오류는 다시 시도해 성공하면 결과를 돌려준다")
	void retriesServerError() {
		server.expect(once(), requestTo(URL)).andRespond(withServerError());
		server.expect(once(), requestTo(URL)).andRespond(withSuccess(OK_BODY, MediaType.APPLICATION_JSON));

		assertThat(client.fetch(REQUEST)).containsKeys("anchor", "12");
		server.verify();
	}

	@Test
	@DisplayName("호출 한도 초과(429)가 계속되면 최대 횟수만큼 시도하고 실패한다")
	void givesUpAfterMaxAttempts() {
		server.expect(times(3), requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

		assertThatThrownBy(() -> client.fetch(REQUEST)).isInstanceOf(DataLabException.class).hasMessageContaining("429");
		server.verify();
	}

	@Test
	@DisplayName("인증 오류 같은 4xx는 다시 시도하지 않고, 오류 메시지에 키를 남기지 않는다")
	void doesNotRetryClientError() {
		server.expect(once(), requestTo(URL))
			.andRespond(withStatus(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
				.body("{\"errorMessage\":\"Authentication failed\",\"errorCode\":\"024\"}"));

		assertThatThrownBy(() -> client.fetch(REQUEST)).isInstanceOf(DataLabException.class)
			.hasMessageContaining("401")
			.hasMessageContaining("024")
			.satisfies(e -> assertThat(e.getMessage()).doesNotContain(SECRET));
		server.verify();
	}

	@Test
	@DisplayName("예상하지 못한 응답은 다시 시도하지 않고 실패한다")
	void rejectsUnexpectedBody() {
		server.expect(once(), requestTo(URL)).andRespond(withSuccess("<html>점검 중</html>", MediaType.TEXT_HTML));

		assertThatThrownBy(() -> client.fetch(REQUEST)).isInstanceOf(DataLabException.class)
			.hasMessageContaining("예상하지 못한 응답");
		server.verify();
	}
}
