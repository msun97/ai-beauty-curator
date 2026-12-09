package com.aibeauty.api.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.aibeauty.api.TestcontainersConfiguration;
import com.aibeauty.api.product.domain.SkinType;
import com.aibeauty.api.profile.domain.SkinProfileRules;

/** 피부 타입·고민 분류 정의와 프로필 입력 선택지 API (4주차, FR-PRF-01) */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SkinProfileOptionsIntegrationTest {

	/** 설명에 쓰지 않는 효능·치료 약속 표현 (화장품 표시·광고 기준, docs/skin-classification.md) */
	private static final Pattern CLAIM_WORDS = Pattern.compile("치료|완화|개선|예방|효과|효능|재생|회복");

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	@DisplayName("로그인 없이 피부 타입 4개, 민감성, 고민 8개, 카테고리 6개, 입력 제한을 표시 순서대로 받는다")
	void optionsForGuests() throws Exception {
		mockMvc.perform(get("/api/skin-profile/options"))
			.andExpect(status().isOk())
			.andExpect(header().string("Cache-Control", Matchers.containsString("max-age=3600")))
			.andExpect(jsonPath("$.skinTypes[*].code").value(Matchers.contains("DRY", "OILY", "COMBINATION", "NORMAL")))
			.andExpect(jsonPath("$.skinTypes[*].name").value(Matchers.contains("건성", "지성", "복합성", "중성")))
			.andExpect(jsonPath("$.skinTypes[*].description").value(Matchers.everyItem(Matchers.not(Matchers.emptyString()))))
			.andExpect(jsonPath("$.sensitivity.description").value(SkinProfileRules.SENSITIVE_DESCRIPTION))
			.andExpect(jsonPath("$.concerns[*].code").value(Matchers.contains("DRYNESS", "TROUBLE", "OILINESS", "PORE",
					"DEAD_SKIN", "REDNESS", "ELASTICITY", "DULLNESS")))
			.andExpect(jsonPath("$.concerns[*].name").value(Matchers.contains("건조", "트러블", "유분", "모공", "각질", "붉은기",
					"탄력", "칙칙함")))
			.andExpect(jsonPath("$.concerns[*].description").value(Matchers.everyItem(Matchers.not(Matchers.emptyString()))))
			.andExpect(jsonPath("$.categories[*].code").value(Matchers.contains("TONER", "SERUM", "CREAM", "SUNCARE",
					"CLEANSING", "MASK")))
			.andExpect(jsonPath("$.limits.maxConcerns").value(3))
			.andExpect(jsonPath("$.limits.maxAvoidedIngredients").value(20))
			.andExpect(jsonPath("$.limits.maxPreferredIngredients").value(10))
			.andExpect(jsonPath("$.limits.maxBudget").value(1_000_000));
	}

	@Test
	@DisplayName("피부 타입 코드는 DB CHECK 제약(프로필·상품 태그)과 정확히 같다")
	void skinTypesMatchDatabase() {
		List<String> codes = Arrays.stream(SkinType.values()).map(Enum::name).sorted().toList();
		for (String constraint : new String[] { "ck_user_skin_profiles_type", "ck_product_skin_types_type" }) {
			String definition = jdbc.queryForObject(
					"SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname = ?", String.class, constraint);
			List<String> allowed = new ArrayList<>();
			Matcher m = Pattern.compile("'([A-Z_]+)'").matcher(definition);
			while (m.find()) allowed.add(m.group(1));
			assertThat(allowed.stream().sorted().toList()).as(constraint).isEqualTo(codes);
		}
	}

	@Test
	@DisplayName("타입·민감성·고민 설명에 효능이나 치료를 약속하는 표현이 없다")
	void descriptionsAvoidClaims() {
		List<String> texts = new ArrayList<>(jdbc.queryForList("SELECT description FROM skin_concerns", String.class));
		Arrays.stream(SkinType.values()).forEach(type -> texts.add(type.description()));
		texts.add(SkinProfileRules.SENSITIVE_DESCRIPTION);
		assertThat(texts).hasSize(SkinType.values().length + 8 + 1);
		for (String text : texts) {
			assertThat(CLAIM_WORDS.matcher(text).find()).as(text).isFalse();
			assertThat(text.length()).as(text).isLessThanOrEqualTo(40);
		}
	}
}
