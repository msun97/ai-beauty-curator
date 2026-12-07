package com.aibeauty.api.compare;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.VerifiedEmails;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;

import jakarta.servlet.http.Cookie;

/** 회원 비교 목록 API (FR-CMP-01). 회원마다 새로 가입해, 그 회원의 목록만 확인한다 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CompareListApiIntegrationTest {

	private static final String PATH = "/api/users/me/compare-items";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("담은 순서대로 쌓이고, 다시 담아도 그대로, 4번째는 409, 빼면 다시 담을 수 있다")
	void addUpToThree() throws Exception {
		long a = product("SERUM");
		long b = product("SERUM");
		long c = product("SERUM");
		long d = product("SERUM");
		Cookie member = member();

		add(member, a).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1));
		add(member, b);
		add(member, c).andExpect(jsonPath("$.items.length()").value(3))
			.andExpect(jsonPath("$.items[0].product.id").value(a))
			.andExpect(jsonPath("$.items[2].product.id").value(c))
			.andExpect(jsonPath("$.mixedCategory").value(false))
			.andExpect(jsonPath("$.maxItems").value(3));
		add(member, a).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(3));
		add(member, d).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("COMPARE_LIMIT_EXCEEDED"));

		mockMvc.perform(withCsrf(delete(PATH + "/" + b), member)).andExpect(status().isNoContent());
		mockMvc.perform(withCsrf(delete(PATH + "/" + b), member)).andExpect(status().isNoContent());
		add(member, d).andExpect(status().isOk()).andExpect(jsonPath("$.items[2].product.id").value(d));
		mockMvc.perform(get(PATH).cookie(member)).andExpect(jsonPath("$.items.length()").value(3));
	}

	@Test
	@DisplayName("카테고리가 다른 상품도 담고 mixedCategory로 알린다")
	void mixedCategory() throws Exception {
		Cookie member = member();
		add(member, product("SERUM"));
		add(member, product("CREAM")).andExpect(status().isOk()).andExpect(jsonPath("$.mixedCategory").value(true));
	}

	@Test
	@DisplayName("동시에 여러 개를 담아도 3개를 넘지 않는다")
	void concurrentAddsStayWithinLimit() throws Exception {
		Cookie member = member();
		List<Long> products = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			products.add(product("TONER"));
		}
		ExecutorService pool = Executors.newFixedThreadPool(6);
		try {
			List<Callable<Integer>> tasks = products.stream()
				.<Callable<Integer>>map(id -> () -> add(member, id).andReturn().getResponse().getStatus())
				.toList();
			List<Integer> statuses = new ArrayList<>();
			for (Future<Integer> future : pool.invokeAll(tasks)) {
				statuses.add(future.get());
			}
			assertThat(statuses).filteredOn(s -> s == 200).hasSize(3);
			assertThat(statuses).filteredOn(s -> s == 409).hasSize(3);
		}
		finally {
			pool.shutdown();
		}
		assertThat(count(member)).isEqualTo(3);
	}

	@Test
	@DisplayName("숨겨진 상품은 목록에서 빠지고 자리를 비우며, 없거나 숨긴 상품은 담을 수 없다")
	void hiddenProducts() throws Exception {
		long a = product("MASK");
		long b = product("MASK");
		long c = product("MASK");
		long d = product("MASK");
		Cookie member = member();
		add(member, a);
		add(member, b);
		add(member, c);

		jdbc.update("UPDATE products SET status = 'HIDDEN' WHERE id = ?", a);
		mockMvc.perform(get(PATH).cookie(member)).andExpect(jsonPath("$.items.length()").value(2));
		add(member, d).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(3));

		add(member, a).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
		add(member, Long.MAX_VALUE).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("비회원 목록을 옮기면 계정 것이 먼저, 남은 자리만 순서대로 채우고 못 담은 것을 알려준다")
	void mergeGuestList() throws Exception {
		long kept = product("CREAM");
		long duplicate = product("CREAM");
		long first = product("CREAM");
		long hidden = product("CREAM");
		jdbc.update("UPDATE products SET status = 'HIDDEN' WHERE id = ?", hidden);
		Cookie member = member();
		add(member, kept);
		add(member, duplicate);

		merge(member, "[" + duplicate + "," + hidden + "," + first + "]").andExpect(status().isOk())
			.andExpect(jsonPath("$.list.items.length()").value(3))
			.andExpect(jsonPath("$.list.items[0].product.id").value(kept))
			.andExpect(jsonPath("$.list.items[1].product.id").value(duplicate))
			.andExpect(jsonPath("$.list.items[2].product.id").value(first))
			.andExpect(jsonPath("$.notAdded.length()").value(1))
			.andExpect(jsonPath("$.notAdded[0]").value(hidden));

		long overflow = product("CREAM");
		merge(member, "[" + overflow + "]").andExpect(jsonPath("$.list.items.length()").value(3))
			.andExpect(jsonPath("$.notAdded[0]").value(overflow));
	}

	@Test
	@DisplayName("빈 계정에 옮기면 비회원 목록 순서가 그대로, 4개 이상 보내거나 목록이 없으면 400")
	void mergeKeepsGuestOrder() throws Exception {
		long a = product("SUNCARE");
		long b = product("SUNCARE");
		long c = product("SUNCARE");
		Cookie member = member();

		merge(member, "[" + c + "," + a + "," + b + "]").andExpect(jsonPath("$.list.items[0].product.id").value(c))
			.andExpect(jsonPath("$.list.items[1].product.id").value(a))
			.andExpect(jsonPath("$.list.items[2].product.id").value(b))
			.andExpect(jsonPath("$.notAdded.length()").value(0));

		merge(member, "[1,2,3,4]").andExpect(status().isBadRequest());
		mockMvc.perform(withCsrf(post(PATH + "/merge"), member).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("로그인하지 않았으면 401, CSRF 헤더 없이 담으면 403")
	void requiresLoginAndCsrf() throws Exception {
		long product = product("SERUM");
		mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
		Cookie member = member();
		mockMvc.perform(put(PATH + "/" + product).cookie(member)).andExpect(status().isForbidden());
	}

	// --- 도움 함수 ---------------------------------------------------------------

	ResultActions add(Cookie member, long productId) throws Exception {
		return mockMvc.perform(withCsrf(put(PATH + "/" + productId), member));
	}

	ResultActions merge(Cookie member, String productIds) throws Exception {
		return mockMvc.perform(withCsrf(post(PATH + "/merge"), member).contentType(MediaType.APPLICATION_JSON)
			.content("{\"productIds\":" + productIds + "}"));
	}

	int count(Cookie member) throws Exception {
		String body = mockMvc.perform(get(PATH).cookie(member)).andReturn().getResponse().getContentAsString();
		return ((List<?>) com.jayway.jsonpath.JsonPath.read(body, "$.items")).size();
	}

	Cookie member() throws Exception {
		String email = "cmp-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
		return mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getCookie(AuthCookies.ACCESS_TOKEN);
	}

	static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder, Cookie member) {
		return builder.header("X-Requested-With", "fetch").cookie(member);
	}

	long product(String category) {
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "출처-" + UUID.randomUUID());
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"브랜드-" + UUID.randomUUID());
		return jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories WHERE code = ?), ?, ?, 20000, 'COMPLETE', current_date, now(), now())
				RETURNING id
				""", Long.class, brand, category, source, "비교-" + UUID.randomUUID());
	}
}
