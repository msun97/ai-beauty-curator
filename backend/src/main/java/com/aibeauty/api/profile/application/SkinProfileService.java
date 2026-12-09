package com.aibeauty.api.profile.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.auth.application.SkinDataConsentService;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.global.error.ErrorCode;
import com.aibeauty.api.product.domain.SkinType;
import com.aibeauty.api.profile.api.dto.ReqSkinProfileDTO;
import com.aibeauty.api.profile.api.dto.ResSkinProfileDTO;
import com.aibeauty.api.profile.api.dto.ResSkinProfileDTO.CodeName;
import com.aibeauty.api.profile.domain.ProfileErrorCode;
import com.aibeauty.api.user.domain.UserRepository;

/**
 * 피부 프로필 저장·조회 (FR-PRF-01, 04, 06).
 *
 * - 저장은 전체 교체다. 처음이면 만들고, 있으면 고민·관심 카테고리 목록까지 통째로 바꾼다.
 * - 피부 정보라 저장할 때 피부 정보 동의를 확인한다 (FIX-013).
 * - 회원 행을 잠가 같은 회원의 저장·동의 철회를 한 번에 하나씩 처리한다. 동시에 저장해도 목록이 섞이지 않고,
 *   철회와 겹쳐도 철회 뒤에 프로필이 남지 않는다.
 * - 비회원이 입력한 프로필(FR-PRF-05)은 화면이 가입 직후 이 저장을 호출해 회원 프로필로 옮긴다.
 */
@Service
public class SkinProfileService {

	private final NamedParameterJdbcTemplate jdbc;
	private final UserRepository userRepository;
	private final SkinDataConsentService skinDataConsentService;
	private final Clock clock;

	public SkinProfileService(NamedParameterJdbcTemplate jdbc, UserRepository userRepository,
			SkinDataConsentService skinDataConsentService, Clock clock) {
		this.jdbc = jdbc;
		this.userRepository = userRepository;
		this.skinDataConsentService = skinDataConsentService;
		this.clock = clock;
	}

	/** 내 프로필. 아직 입력하지 않았으면 SKIN_PROFILE_NOT_FOUND */
	@Transactional(readOnly = true)
	public ResSkinProfileDTO get(Long userId) {
		MapSqlParameterSource params = new MapSqlParameterSource("userId", userId);
		List<ResSkinProfileDTO> rows = jdbc.query("""
				SELECT skin_type, is_sensitive, budget_min, budget_max, updated_at
				FROM user_skin_profiles WHERE user_id = :userId
				""", params, (rs, i) -> {
			SkinType type = SkinType.valueOf(rs.getString("skin_type"));
			return new ResSkinProfileDTO(new CodeName(type.name(), type.label()), rs.getBoolean("is_sensitive"),
					List.of(), (Integer) rs.getObject("budget_min"), (Integer) rs.getObject("budget_max"), List.of(),
					rs.getTimestamp("updated_at").toInstant());
		});
		if (rows.isEmpty()) {
			throw new BusinessException(ProfileErrorCode.SKIN_PROFILE_NOT_FOUND);
		}
		ResSkinProfileDTO profile = rows.getFirst();
		List<CodeName> concerns = jdbc.query("""
				SELECT c.code, c.name FROM user_skin_concerns u JOIN skin_concerns c ON c.id = u.concern_id
				WHERE u.user_id = :userId ORDER BY c.display_order
				""", params, (rs, i) -> new CodeName(rs.getString("code"), rs.getString("name")));
		List<CodeName> categories = jdbc.query("""
				SELECT c.code, c.name FROM user_interest_categories u JOIN categories c ON c.id = u.category_id
				WHERE u.user_id = :userId ORDER BY c.display_order
				""", params, (rs, i) -> new CodeName(rs.getString("code"), rs.getString("name")));
		return new ResSkinProfileDTO(profile.skinType(), profile.sensitive(), concerns, profile.budgetMin(),
				profile.budgetMax(), categories, profile.updatedAt());
	}

	/** 저장·수정 (전체 교체). 저장된 프로필을 돌려준다 */
	@Transactional
	public ResSkinProfileDTO save(Long userId, ReqSkinProfileDTO request) {
		userRepository.findByIdForUpdate(userId)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
		skinDataConsentService.requireConsent(userId);

		List<Long> concernIds = resolveCodes("skin_concerns", request.concernsOrEmpty(),
				ProfileErrorCode.INVALID_CONCERN);
		List<Long> categoryIds = resolveCodes("categories", request.interestCategoriesOrEmpty(),
				ProfileErrorCode.INVALID_CATEGORY);
		if (request.budgetMin() != null && request.budgetMax() != null && request.budgetMin() > request.budgetMax()) {
			throw new BusinessException(ProfileErrorCode.INVALID_BUDGET_RANGE);
		}

		Timestamp now = Timestamp.from(clock.instant());
		MapSqlParameterSource params = new MapSqlParameterSource().addValue("userId", userId)
			.addValue("skinType", request.skinType().name())
			.addValue("sensitive", request.sensitive())
			.addValue("budgetMin", request.budgetMin())
			.addValue("budgetMax", request.budgetMax())
			.addValue("now", now);
		jdbc.update("""
				INSERT INTO user_skin_profiles (user_id, skin_type, is_sensitive, budget_min, budget_max, created_at, updated_at)
				VALUES (:userId, :skinType, :sensitive, :budgetMin, :budgetMax, :now, :now)
				ON CONFLICT (user_id) DO UPDATE SET skin_type = EXCLUDED.skin_type, is_sensitive = EXCLUDED.is_sensitive,
				    budget_min = EXCLUDED.budget_min, budget_max = EXCLUDED.budget_max, updated_at = EXCLUDED.updated_at
				""", params);

		jdbc.update("DELETE FROM user_skin_concerns WHERE user_id = :userId", params);
		for (Long concernId : concernIds) {
			jdbc.update("INSERT INTO user_skin_concerns (user_id, concern_id) VALUES (:userId, :id)",
					new MapSqlParameterSource().addValue("userId", userId).addValue("id", concernId));
		}
		jdbc.update("DELETE FROM user_interest_categories WHERE user_id = :userId", params);
		for (Long categoryId : categoryIds) {
			jdbc.update("INSERT INTO user_interest_categories (user_id, category_id) VALUES (:userId, :id)",
					new MapSqlParameterSource().addValue("userId", userId).addValue("id", categoryId));
		}
		return get(userId);
	}

	/** 기준 코드를 ID로 바꾼다. 없는 코드이거나 같은 코드가 두 번 있으면 error */
	private List<Long> resolveCodes(String table, List<String> codes, ErrorCode error) {
		if (codes.isEmpty()) {
			return List.of();
		}
		if (new HashSet<>(codes).size() != codes.size()) {
			throw new BusinessException(error);
		}
		Map<String, Long> ids = new HashMap<>();
		jdbc.query("SELECT id, code FROM " + table + " WHERE code IN (:codes)", new MapSqlParameterSource("codes", codes),
				rs -> {
					ids.put(rs.getString("code"), rs.getLong("id"));
				});
		if (ids.size() != codes.size()) {
			throw new BusinessException(error);
		}
		return codes.stream().map(ids::get).toList();
	}
}
