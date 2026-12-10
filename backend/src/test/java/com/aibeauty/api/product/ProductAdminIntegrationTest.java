package com.aibeauty.api.product;

import static com.aibeauty.api.AdminAccounts.withCsrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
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

import com.aibeauty.api.AdminAccounts;
import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.global.mail.AuthMailSender;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/** 관리자 상품 등록·수정 (FR-ADM-01) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductAdminIntegrationTest {

	private static final String PATH = "/api/admin/products";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	AuthMailSender mailSender;

	AdminAccounts accounts;
	String suffix;
	String ingredient;

	@BeforeEach
	void setUp() {
		accounts = new AdminAccounts(mockMvc, jdbc);
		suffix = UUID.randomUUID().toString().substring(0, 8);
		ingredient = "관리자테스트성분" + suffix;
		jdbc.update("INSERT INTO ingredients (standard_name, created_at, updated_at) VALUES (?, now(), now())", ingredient);
	}

	@Test
	@DisplayName("관리자가 아니면 403, 비로그인은 401")
	void adminOnly() throws Exception {
		Cookie member = accounts.member();
		mockMvc.perform(get(PATH).cookie(member)).andExpect(status().isForbidden());
		mockMvc.perform(withCsrf(post(PATH), member).contentType(MediaType.APPLICATION_JSON).content(body("브랜드", "상품", "ACTIVE", 10000)))
			.andExpect(status().isForbidden());
		mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("등록하면 브랜드를 만들고 전성분을 매칭하며, 공개 상품 상세에 바로 나온다")
	void create() throws Exception {
		Cookie admin = accounts.admin();
		String brand = "관리자브랜드" + suffix;
		String response = mockMvc
			.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON).content(body(brand, "수분크림", "ACTIVE", 25000)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.brand").value(brand))
			.andExpect(jsonPath("$.categoryCode").value("CREAM"))
			.andExpect(jsonPath("$.ingredients.length()").value(2))
			.andExpect(jsonPath("$.ingredients[0].rawName").value(ingredient))
			.andExpect(jsonPath("$.ingredients[0].ingredientId").isNumber())
			.andExpect(jsonPath("$.ingredients[1].rawName").value("없는성분" + suffix))
			.andExpect(jsonPath("$.ingredients[1].ingredientId").doesNotExist())
			.andExpect(jsonPath("$.skinTypes", Matchers.contains("DRY")))
			.andExpect(jsonPath("$.concernCodes", Matchers.contains("DRYNESS")))
			.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(response, "$.id")).longValue();

		mockMvc.perform(get("/api/products/" + id)).andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("수분크림"));
		mockMvc.perform(get(PATH).cookie(admin).param("query", brand))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].id").value(id))
			.andExpect(jsonPath("$.items[0].ingredientCount").value(2))
			.andExpect(jsonPath("$.items[0].matchedCount").value(1))
			.andExpect(jsonPath("$.items[0].price").value(25000));
	}

	@Test
	@DisplayName("수정해서 숨기면 공개 상세에서 사라지고, 같은 브랜드+이름은 409")
	void updateAndDuplicate() throws Exception {
		Cookie admin = accounts.admin();
		String brand = "관리자브랜드" + suffix;
		long id = create(admin, brand, "토너");
		create(admin, brand, "세럼");

		mockMvc.perform(withCsrf(put(PATH + "/" + id), admin).contentType(MediaType.APPLICATION_JSON).content(body(brand, "토너 리뉴얼", "HIDDEN", 18000)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("토너 리뉴얼"))
			.andExpect(jsonPath("$.status").value("HIDDEN"))
			.andExpect(jsonPath("$.price").value(18000));
		mockMvc.perform(get("/api/products/" + id)).andExpect(status().isNotFound());

		mockMvc.perform(withCsrf(put(PATH + "/" + id), admin).contentType(MediaType.APPLICATION_JSON).content(body(brand, "세럼", "ACTIVE", 18000)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("PRODUCT_DUPLICATE"));
		mockMvc.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON).content(body(brand, "세럼", "ACTIVE", 1)))
			.andExpect(status().isConflict());
	}

	@Test
	@DisplayName("필수값이 없거나 코드가 틀리면 400, 없는 상품은 404")
	void invalid() throws Exception {
		Cookie admin = accounts.admin();
		mockMvc.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON).content(body("", "상품", "ACTIVE", 1)))
			.andExpect(status().isBadRequest());
		mockMvc.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON)
			.content(body("브랜드" + suffix, "상품", "ACTIVE", 1).replace("\"CREAM\"", "\"NOPE\"")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("UNKNOWN_CATEGORY"));
		mockMvc.perform(get(PATH + "/999999999").cookie(admin)).andExpect(status().isNotFound());
		mockMvc.perform(get(PATH + "/options").cookie(admin)).andExpect(status().isOk())
			.andExpect(jsonPath("$.categories[0].code").value("TONER"))
			.andExpect(jsonPath("$.skinTypes.length()").value(4));
	}

	long create(Cookie admin, String brand, String name) throws Exception {
		String response = mockMvc
			.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON).content(body(brand, name, "ACTIVE", 10000)))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(response, "$.id")).longValue();
	}

	String body(String brand, String name, String status, int price) {
		return """
				{"brand": "%s", "name": "%s", "categoryCode": "CREAM", "description": "설명", "imageUrl": "https://example.com/a.jpg",
				 "volume": "50ml", "price": %d, "ingredients": "%s, 없는성분%s", "skinTypes": ["DRY"], "concernCodes": ["DRYNESS"],
				 "sourceUrl": "", "status": "%s"}
				""".formatted(brand, name, price, ingredient, suffix, status);
	}
}
