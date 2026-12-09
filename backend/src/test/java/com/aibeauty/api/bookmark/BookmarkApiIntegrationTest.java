package com.aibeauty.api.bookmark;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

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
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/** 북마크 API (FR-SHR-01). 회원마다 새로 가입해, 그 회원의 북마크만 확인한다 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookmarkApiIntegrationTest {

	private static final String PATH = "/api/users/me/bookmarks";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("추가하면 저장 시각과 함께 남고, 다시 추가해도 시각 그대로 한 줄, 해제는 없어도 204")
	void addIsIdempotentAndRemove() throws Exception {
		long product = product();
		Cookie member = member();

		String created = add(member, product).andExpect(status().isOk())
			.andExpect(jsonPath("$.productId").value(product))
			.andReturn().getResponse().getContentAsString();
		String again = add(member, product).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		assertThat((String) JsonPath.read(again, "$.createdAt")).isEqualTo(JsonPath.read(created, "$.createdAt"));
		assertThat(jdbc.queryForObject("SELECT count(*) FROM bookmarks WHERE product_id = ?", Integer.class, product))
			.isEqualTo(1);

		mockMvc.perform(withCsrf(delete(PATH + "/" + product), member)).andExpect(status().isNoContent());
		mockMvc.perform(withCsrf(delete(PATH + "/" + product), member)).andExpect(status().isNoContent());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM bookmarks WHERE product_id = ?", Integer.class, product))
			.isZero();
	}

	@Test
	@DisplayName("목록은 최근 저장순으로 상품 카드와 함께, 페이지를 나누고, 다른 회원 것은 보이지 않는다")
	void listRecentFirst() throws Exception {
		long first = product();
		long second = product();
		Cookie member = member();
		Cookie other = member();

		add(member, first);
		add(member, second);
		add(other, first);
		// 같은 시각에 저장될 수 있어 순서를 확실히 한다
		jdbc.update("UPDATE bookmarks SET created_at = created_at - interval '1 minute' WHERE product_id = ?", first);

		mockMvc.perform(get(PATH).cookie(member))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.items[0].product.id").value(second))
			.andExpect(jsonPath("$.items[0].product.categoryCode").value("SERUM"))
			.andExpect(jsonPath("$.items[0].createdAt").exists())
			.andExpect(jsonPath("$.items[1].product.id").value(first))
			.andExpect(jsonPath("$.hasNext").value(false));
		mockMvc.perform(get(PATH).param("size", "1").cookie(member))
			.andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.hasNext").value(true));
		mockMvc.perform(get(PATH).param("size", "1").param("page", "1").cookie(member))
			.andExpect(jsonPath("$.items[0].product.id").value(first))
			.andExpect(jsonPath("$.hasNext").value(false));
		mockMvc.perform(get(PATH).param("size", "0").cookie(member)).andExpect(status().isBadRequest());

		mockMvc.perform(get(PATH).cookie(other)).andExpect(jsonPath("$.items.length()").value(1));
	}

	@Test
	@DisplayName("없거나 숨긴 상품은 404, 북마크 뒤 숨겨진 상품은 목록에서 빠진다")
	void productMustBeActive() throws Exception {
		long product = product();
		long hidden = product();
		jdbc.update("UPDATE products SET status = 'HIDDEN' WHERE id = ?", hidden);
		Cookie member = member();

		add(member, hidden).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
		add(member, Long.MAX_VALUE).andExpect(status().isNotFound());

		add(member, product).andExpect(status().isOk());
		jdbc.update("UPDATE products SET status = 'HIDDEN' WHERE id = ?", product);
		mockMvc.perform(get(PATH).cookie(member)).andExpect(jsonPath("$.items.length()").value(0));
	}

	@Test
	@DisplayName("북마크 여부: 물어본 순서대로 북마크한 것만, 중복은 한 번, 다른 회원·숨긴 상품은 빠지고, 1~50개가 아니면 400")
	void bookmarkStatus() throws Exception {
		long first = product();
		long second = product();
		long notSaved = product();
		long hidden = product();
		Cookie member = member();
		Cookie other = member();
		add(member, first);
		add(member, second);
		add(member, hidden);
		add(other, notSaved);
		jdbc.update("UPDATE products SET status = 'HIDDEN' WHERE id = ?", hidden);

		String ids = second + "," + notSaved + "," + first + "," + second + "," + hidden + "," + Long.MAX_VALUE;
		mockMvc.perform(get(PATH + "/status").param("productIds", ids).cookie(member))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.bookmarkedProductIds.length()").value(2))
			.andExpect(jsonPath("$.bookmarkedProductIds[0]").value(second))
			.andExpect(jsonPath("$.bookmarkedProductIds[1]").value(first));
		mockMvc.perform(get(PATH + "/status").param("productIds", String.valueOf(first)).cookie(other))
			.andExpect(jsonPath("$.bookmarkedProductIds.length()").value(0));

		String tooMany = LongStream.rangeClosed(1, 51)
			.mapToObj(String::valueOf)
			.collect(Collectors.joining(","));
		mockMvc.perform(get(PATH + "/status").param("productIds", tooMany).cookie(member))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get(PATH + "/status").param("productIds", "abc").cookie(member))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get(PATH + "/status").cookie(member)).andExpect(status().isBadRequest());
		mockMvc.perform(get(PATH + "/status").param("productIds", String.valueOf(first)))
			.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("로그인하지 않았으면 401, CSRF 헤더 없이 추가하면 403")
	void requiresLoginAndCsrf() throws Exception {
		long product = product();
		mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
		Cookie member = member();
		mockMvc.perform(put(PATH + "/" + product).cookie(member)).andExpect(status().isForbidden());
	}

	// --- 도움 함수 ---------------------------------------------------------------

	ResultActions add(Cookie member, long productId) throws Exception {
		return mockMvc.perform(withCsrf(put(PATH + "/" + productId), member));
	}

	Cookie member() throws Exception {
		String email = "bm-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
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

	long product() {
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "출처-" + UUID.randomUUID());
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"브랜드-" + UUID.randomUUID());
		return jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories WHERE code = 'SERUM'), ?, ?, 20000, 'COMPLETE', current_date, now(), now())
				RETURNING id
				""", Long.class, brand, source, "북마크-" + UUID.randomUUID());
	}
}
