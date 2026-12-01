package com.aibeauty.api.compat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import org.hamcrest.Matchers;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.auth.VerifiedEmails;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.aibeauty.api.global.security.AuthCookies;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/**
 * 궁합 API: 상품 상세·목록 배지·대안 추천 (FR-REC-01·02·05, FIX-013).
 * 다른 테스트가 만든 "건성·건조" 상품과 섞이지 않도록 중성·칙칙함 프로필과 선케어 카테고리를 쓴다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CompatApiIntegrationTest {

	private static final String PATH = "/api/users/me/compat";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	AuthMailSender mailSender;

	@Test
	@DisplayName("상품 상세: 잘 맞아요·확인 필요·기피 성분 포함(표기 이름)·데이터 부족을 근거와 함께")
	void productDetail() throws Exception {
		long water = ingredient("물");
		long fragrance = ingredient("향료");
		long good = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(water, "정제수"));
		long check = product("SUNCARE", Set.of("OILY"), Set.of("PORE"), line(water, "정제수"));
		long avoided = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(water, "정제수"), line(fragrance, "Parfum"));
		long partial = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(water, "정제수"), line(null, "미확인"));
		Cookie member = member();
		register(member, fragrance, "AVOIDED");

		mockMvc.perform(get(PATH + "/products/" + good).cookie(member))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.badge.code").value("GOOD"))
			.andExpect(jsonPath("$.badge.label").value("잘 맞아요"))
			.andExpect(jsonPath("$.score").value(100.0))
			.andExpect(jsonPath("$.reason").value("선택하신 고민(칙칙함)과 관련된 특징을 내세운 제품이에요"))
			.andExpect(jsonPath("$.factors", Matchers.hasSize(5)))
			.andExpect(jsonPath("$.factors[0].factor").value("CONCERN"))
			.andExpect(jsonPath("$.avoided", Matchers.hasSize(0)))
			.andExpect(jsonPath("$.disclaimer").value(Matchers.startsWith("정보 기반 적합도이며")));

		mockMvc.perform(get(PATH + "/products/" + check).cookie(member))
			.andExpect(jsonPath("$.badge.code").value("CHECK"))
			.andExpect(jsonPath("$.score").value(0.0));

		mockMvc.perform(get(PATH + "/products/" + avoided).cookie(member))
			.andExpect(jsonPath("$.badge.code").value("AVOID"))
			.andExpect(jsonPath("$.score").doesNotExist())
			.andExpect(jsonPath("$.avoided[0].ingredientId").value(fragrance))
			.andExpect(jsonPath("$.avoided[0].rawName").value("Parfum"))
			.andExpect(jsonPath("$.reason").value(Matchers.endsWith("(Parfum)이(가) 들어 있어요")));

		mockMvc.perform(get(PATH + "/products/" + partial).cookie(member))
			.andExpect(jsonPath("$.badge.code").value("NO_DATA"))
			.andExpect(jsonPath("$.reason").value("성분 정보가 부족해 궁합을 판단하지 않았어요"));

		mockMvc.perform(get(PATH + "/products/" + Long.MAX_VALUE).cookie(member)).andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("프로필을 바꾸면 저장 없이 바로 결과가 바뀐다")
	void reflectsProfileImmediately() throws Exception {
		long good = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(ingredient("물"), "정제수"));
		Cookie member = member();
		mockMvc.perform(get(PATH + "/products/" + good).cookie(member)).andExpect(jsonPath("$.badge.code").value("GOOD"));

		saveProfile(member, "OILY", "PORE");
		mockMvc.perform(get(PATH + "/products/" + good).cookie(member)).andExpect(jsonPath("$.badge.code").value("CHECK"));
	}

	@Test
	@DisplayName("목록 배지: 여러 개를 한 번에(요청 순서), 없거나 숨긴 상품은 빠지고, 0개·51개 이상은 400")
	void badges() throws Exception {
		long water = ingredient("물");
		long fragrance = ingredient("향료");
		long good = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(water, "정제수"));
		long avoided = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(fragrance, "향료"));
		long hidden = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(water, "정제수"));
		jdbc.update("UPDATE products SET status = 'HIDDEN' WHERE id = ?", hidden);
		Cookie member = member();
		register(member, fragrance, "AVOIDED");

		String body = mockMvc.perform(get(PATH + "/badges").param("productIds", avoided + "," + hidden + "," + good + ",999999999")
			.cookie(member)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		List<Number> ids = JsonPath.read(body, "$.items[*].productId");
		assertThat(ids.stream().map(Number::longValue).toList()).containsExactly(avoided, good);
		assertThat((List<String>) JsonPath.read(body, "$.items[*].badge.code")).containsExactly("AVOID", "GOOD");
		assertThat((String) JsonPath.read(body, "$.items[1].reason")).contains("칙칙함");

		String fiftyOne = LongStream.rangeClosed(1, 51).mapToObj(String::valueOf).collect(Collectors.joining(","));
		mockMvc.perform(get(PATH + "/badges").param("productIds", fiftyOne).cookie(member)).andExpect(status().isBadRequest());
		mockMvc.perform(get(PATH + "/badges").cookie(member)).andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("대안: 같은 카테고리에서 기준·기피·확인 필요·다른 카테고리 상품은 빼고 '잘 맞아요'만 최대 3개 (같은 점수는 ID 순)")
	void alternatives() throws Exception {
		long water = ingredient("물");
		long fragrance = ingredient("향료");
		long base = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(water, "정제수"));
		long g1 = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(water, "정제수"));
		long g2 = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(water, "정제수"));
		long g3 = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(water, "정제수"));
		long g4 = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(water, "정제수"));
		long avoided = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(fragrance, "향료"));
		long otherCategory = product("CREAM", Set.of("NORMAL"), Set.of("DULLNESS"), line(water, "정제수"));
		Cookie member = member();
		register(member, fragrance, "AVOIDED");

		String body = mockMvc.perform(get(PATH + "/products/" + base + "/alternatives").cookie(member))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", Matchers.hasSize(3)))
			.andExpect(jsonPath("$.items[*].badge.code").value(Matchers.everyItem(Matchers.is("GOOD"))))
			.andExpect(jsonPath("$.items[*].product.categoryCode").value(Matchers.everyItem(Matchers.is("SUNCARE"))))
			.andExpect(jsonPath("$.disclaimer").value(Matchers.startsWith("정보 기반 적합도이며")))
			.andReturn().getResponse().getContentAsString();
		List<Long> ids = ((List<Number>) JsonPath.read(body, "$.items[*].product.id")).stream().map(Number::longValue).toList();
		assertThat(ids).doesNotContain(base, avoided, otherCategory, g4);
		assertThat(ids).containsExactly(g1, g2, g3);
	}

	@Test
	@DisplayName("대안이 없으면 빈 목록, 없는 기준 상품은 404")
	void noAlternatives() throws Exception {
		long only = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(ingredient("물"), "정제수"));
		Cookie member = member();
		saveProfile(member, "DRY", "ELASTICITY"); // 이 프로필에 '잘 맞아요'인 선케어 상품은 없다
		mockMvc.perform(get(PATH + "/products/" + only + "/alternatives").cookie(member))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items", Matchers.hasSize(0)));
		mockMvc.perform(get(PATH + "/products/" + Long.MAX_VALUE + "/alternatives").cookie(member))
			.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("피부 정보 동의를 철회했으면 셋 다 403, 프로필이 없으면 404 SKIN_PROFILE_NOT_FOUND, 비로그인 401")
	void consentProfileLogin() throws Exception {
		long good = product("SUNCARE", Set.of("NORMAL"), Set.of("DULLNESS"), line(ingredient("물"), "정제수"));
		Cookie member = member();
		mockMvc.perform(withCsrf(delete("/api/users/me/consents/skin-data"), member)).andExpect(status().isOk());

		for (MockHttpServletRequestBuilder request : List.of(get(PATH + "/products/" + good),
				get(PATH + "/badges").param("productIds", String.valueOf(good)), get(PATH + "/products/" + good + "/alternatives"))) {
			mockMvc.perform(request.cookie(member)).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("SKIN_DATA_CONSENT_REQUIRED"));
		}

		mockMvc.perform(withCsrf(put("/api/users/me/consents/skin-data"), member)).andExpect(status().isOk());
		mockMvc.perform(get(PATH + "/products/" + good).cookie(member)).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("SKIN_PROFILE_NOT_FOUND"));

		mockMvc.perform(get(PATH + "/products/" + good)).andExpect(status().isUnauthorized());
	}

	// --- 도움 함수 ---------------------------------------------------------------

	record Line(Long ingredientId, String rawName) {
	}

	static Line line(Long ingredientId, String rawName) {
		return new Line(ingredientId, rawName);
	}

	Cookie member() throws Exception {
		String email = "compat-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
		Cookie access = mockMvc
			.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
				.header("X-Requested-With", "fetch")
				.content(VerifiedEmails.signupBody(VerifiedEmails.issueToken(jdbc, email), "password123")))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getCookie(AuthCookies.ACCESS_TOKEN);
		saveProfile(access, "NORMAL", "DULLNESS");
		return access;
	}

	void saveProfile(Cookie member, String skinType, String concern) throws Exception {
		mockMvc.perform(withCsrf(put("/api/users/me/skin-profile"), member).contentType(MediaType.APPLICATION_JSON)
			.content("{\"skinType\":\"" + skinType + "\",\"sensitive\":false,\"concerns\":[\"" + concern + "\"]}"))
			.andExpect(status().isOk());
	}

	void register(Cookie member, long ingredientId, String type) throws Exception {
		mockMvc.perform(withCsrf(put("/api/users/me/ingredient-preferences/" + ingredientId), member)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"type\":\"" + type + "\"}")).andExpect(status().isOk());
	}

	static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder, Cookie member) {
		return builder.header("X-Requested-With", "fetch").cookie(member);
	}

	long ingredient(String name) {
		return jdbc.queryForObject(
				"INSERT INTO ingredients (standard_name, created_at, updated_at) VALUES (?, now(), now()) RETURNING id",
				Long.class, name + "-" + UUID.randomUUID());
	}

	long product(String category, Set<String> skinTypes, Set<String> concerns, Line... lines) {
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "출처-" + UUID.randomUUID());
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class,
				"브랜드-" + UUID.randomUUID());
		long id = jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, price, ingredient_status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories WHERE code = ?), ?, ?, 20000, 'COMPLETE', current_date, now(), now())
				RETURNING id
				""", Long.class, brand, category, source, "궁합-" + UUID.randomUUID());
		skinTypes.forEach(t -> jdbc.update("INSERT INTO product_skin_types VALUES (?, ?)", id, t));
		concerns.forEach(c -> jdbc.update(
				"INSERT INTO product_concern_tags (product_id, concern_id) SELECT ?, id FROM skin_concerns WHERE code = ?", id, c));
		List<Line> list = Arrays.asList(lines);
		for (int i = 0; i < list.size(); i++) {
			jdbc.update("INSERT INTO product_ingredients VALUES (?, ?, ?, ?)", id, i + 1, list.get(i).ingredientId(),
					list.get(i).rawName());
		}
		return id;
	}
}
