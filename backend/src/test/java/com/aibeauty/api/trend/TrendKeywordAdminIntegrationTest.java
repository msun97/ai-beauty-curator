package com.aibeauty.api.trend;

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

/** 트렌드 키워드 그룹 관리 (FR-ADM-09) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TrendKeywordAdminIntegrationTest {

	private static final String PATH = "/api/admin/trend-keywords";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	AuthMailSender mailSender;

	AdminAccounts accounts;
	String suffix;
	long productId;

	@BeforeEach
	void setUp() {
		accounts = new AdminAccounts(mockMvc, jdbc);
		suffix = UUID.randomUUID().toString().substring(0, 8);
		long source = jdbc.queryForObject("INSERT INTO data_sources (name, source_type) VALUES (?, 'MANUAL') RETURNING id",
				Long.class, "트렌드출처-" + suffix);
		long brand = jdbc.queryForObject("INSERT INTO brands (name) VALUES (?) RETURNING id", Long.class, "트렌드브랜드" + suffix);
		productId = jdbc.queryForObject("""
				INSERT INTO products (brand_id, category_id, data_source_id, name, ingredient_status, status,
				                      source_collected_at, created_at, updated_at)
				VALUES (?, (SELECT id FROM categories LIMIT 1), ?, ?, 'COMPLETE', 'ACTIVE', current_date, now(), now())
				RETURNING id
				""", Long.class, brand, source, "트렌드상품" + suffix);
	}

	@Test
	@DisplayName("관리자가 아니면 403")
	void adminOnly() throws Exception {
		Cookie member = accounts.member();
		mockMvc.perform(get(PATH).cookie(member)).andExpect(status().isForbidden());
		mockMvc.perform(get("/api/admin/trend-collections").cookie(member)).andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("상품 그룹을 등록·수정하고, 한 대상에 그룹은 하나뿐이며 이름도 겹칠 수 없다")
	void createAndUpdate() throws Exception {
		Cookie admin = accounts.admin();
		mockMvc.perform(get(PATH + "/targets").cookie(admin).param("type", "PRODUCT").param("query", "트렌드상품" + suffix))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value(productId))
			.andExpect(jsonPath("$[0].name").value("트렌드브랜드" + suffix + " 트렌드상품" + suffix));

		String created = mockMvc.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON)
				.content(body("그룹" + suffix, "\" 레티놀 크림 \", \"레티놀 크림\", \"retinol cream\"", true)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.targetType").value("PRODUCT"))
			.andExpect(jsonPath("$.targetId").value(productId))
			.andExpect(jsonPath("$.keywords", Matchers.contains("레티놀 크림", "retinol cream")))
			.andExpect(jsonPath("$.active").value(true))
			.andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(created, "$.id")).longValue();

		mockMvc.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON)
				.content(body("다른그룹" + suffix, "\"레티놀\"", true)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("TARGET_DUPLICATE"));

		mockMvc.perform(withCsrf(put(PATH + "/" + id), admin).contentType(MediaType.APPLICATION_JSON)
				.content(body("그룹" + suffix, "\"레티놀 크림\"", false)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.active").value(false))
			.andExpect(jsonPath("$.keywords.length()").value(1));

		mockMvc.perform(get(PATH).cookie(admin)).andExpect(status().isOk())
			.andExpect(jsonPath("$[0].anchor").value(true));
	}

	@Test
	@DisplayName("기준 그룹은 고칠 수 없고, 검색어가 없거나 6개 이상이면 400")
	void invalid() throws Exception {
		Cookie admin = accounts.admin();
		long anchor = jdbc.queryForObject("SELECT id FROM trend_keywords WHERE is_anchor LIMIT 1", Long.class);
		mockMvc.perform(withCsrf(put(PATH + "/" + anchor), admin).contentType(MediaType.APPLICATION_JSON)
				.content(body("기준 바꾸기" + suffix, "\"화장품\"", true)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("ANCHOR_NOT_EDITABLE"));
		mockMvc.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON).content(body("빈" + suffix, "", true)))
			.andExpect(status().isBadRequest());
		mockMvc.perform(withCsrf(post(PATH), admin).contentType(MediaType.APPLICATION_JSON)
				.content(body("많음" + suffix, "\"a\",\"b\",\"c\",\"d\",\"e\",\"f\"", true)))
			.andExpect(status().isBadRequest());
	}

	String body(String groupName, String keywords, boolean active) {
		return """
				{"targetType": "PRODUCT", "targetId": %d, "groupName": "%s", "keywords": [%s], "excludeKeywords": [],
				 "active": %s}
				""".formatted(productId, groupName, keywords, active);
	}
}
