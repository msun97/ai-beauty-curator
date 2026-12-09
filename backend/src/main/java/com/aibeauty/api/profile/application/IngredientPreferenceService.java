package com.aibeauty.api.profile.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.auth.application.SkinDataConsentService;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.profile.domain.PreferenceType;
import com.aibeauty.api.profile.domain.ProfileErrorCode;
import com.aibeauty.api.user.domain.UserRepository;

/**
 * 선호·기피 성분 설정 (FR-PRF-02, 03).
 *
 * - 성분은 표준 성분 ID로 등록한다. 화면은 자동완성·lookup으로 별칭을 표준 성분으로 바꾼 뒤 요청한다.
 * - 선호·기피 성분은 피부 정보라(처리방침), 등록할 때 피부 정보 동의를 확인한다 (FIX-013).
 * - 같은 회원의 등록은 회원 행을 잠가 한 번에 하나씩 처리한다. 동시에 여러 개를 등록해도 개수 제한을 넘지 않고,
 *   동의 철회(같은 행을 잠금)와 겹쳐도 철회 뒤에 성분이 남지 않는다.
 * - 이미 반대쪽 목록에 있으면 옮기지 않고 거절한다. 같은 목록에 다시 등록하면 그대로 둔다.
 */
@Service
public class IngredientPreferenceService {

	private final NamedParameterJdbcTemplate jdbc;
	private final UserRepository userRepository;
	private final SkinDataConsentService skinDataConsentService;
	private final Clock clock;

	public IngredientPreferenceService(NamedParameterJdbcTemplate jdbc, UserRepository userRepository,
			SkinDataConsentService skinDataConsentService, Clock clock) {
		this.jdbc = jdbc;
		this.userRepository = userRepository;
		this.skinDataConsentService = skinDataConsentService;
		this.clock = clock;
	}

	/** 선호·기피 목록. 각각 등록한 순서대로 */
	@Transactional(readOnly = true)
	public Preferences list(Long userId) {
		List<Item> items = jdbc.query("""
				SELECT p.ingredient_id, i.standard_name, p.preference_type, p.created_at
				FROM user_ingredient_preferences p JOIN ingredients i ON i.id = p.ingredient_id
				WHERE p.user_id = :userId
				ORDER BY p.created_at, p.ingredient_id
				""", new MapSqlParameterSource("userId", userId),
				(rs, i) -> new Item(rs.getLong("ingredient_id"), rs.getString("standard_name"),
						PreferenceType.valueOf(rs.getString("preference_type")),
						rs.getTimestamp("created_at").toInstant()));
		return new Preferences(filter(items, PreferenceType.PREFERRED), filter(items, PreferenceType.AVOIDED));
	}

	@Transactional
	public void register(Long userId, long ingredientId, PreferenceType type) {
		userRepository.findByIdForUpdate(userId)
			.orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
		skinDataConsentService.requireConsent(userId);

		MapSqlParameterSource params = new MapSqlParameterSource().addValue("userId", userId)
			.addValue("ingredientId", ingredientId)
			.addValue("type", type.name());
		Integer exists = jdbc.queryForObject("SELECT count(*) FROM ingredients WHERE id = :ingredientId", params,
				Integer.class);
		if (exists == null || exists == 0) {
			throw new BusinessException(CommonErrorCode.NOT_FOUND, "ingredientId=" + ingredientId);
		}

		List<String> current = jdbc.queryForList("""
				SELECT preference_type FROM user_ingredient_preferences
				WHERE user_id = :userId AND ingredient_id = :ingredientId
				""", params, String.class);
		if (!current.isEmpty()) {
			PreferenceType registered = PreferenceType.valueOf(current.getFirst());
			if (registered == type) {
				return;
			}
			throw BusinessException.withArgs(ProfileErrorCode.PREFERENCE_CONFLICT, registered.label());
		}

		Integer count = jdbc.queryForObject("""
				SELECT count(*) FROM user_ingredient_preferences WHERE user_id = :userId AND preference_type = :type
				""", params, Integer.class);
		if (count != null && count >= type.limit()) {
			throw BusinessException.withArgs(ProfileErrorCode.PREFERENCE_LIMIT_EXCEEDED, type.label(), type.limit());
		}

		jdbc.update("""
				INSERT INTO user_ingredient_preferences (user_id, ingredient_id, preference_type, created_at)
				VALUES (:userId, :ingredientId, :type, :now)
				""", params.addValue("now", Timestamp.from(clock.instant())));
		touchProfile(userId);
	}

	/** 목록에서 빼기. 없는 성분이어도 결과는 같다 */
	@Transactional
	public void remove(Long userId, long ingredientId) {
		int deleted = jdbc.update(
				"DELETE FROM user_ingredient_preferences WHERE user_id = :userId AND ingredient_id = :ingredientId",
				new MapSqlParameterSource().addValue("userId", userId).addValue("ingredientId", ingredientId));
		if (deleted > 0) {
			touchProfile(userId);
		}
	}

	/**
	 * 선호·기피 성분도 피부 프로필의 일부라 바뀌면 프로필 수정 시각을 갱신한다.
	 * 저장된 추천이 지금 프로필과 다른지(profileChanged - FR-PRF-04)를 이 시각 하나로 판단한다. 프로필이 없으면 아무것도 안 한다.
	 */
	private void touchProfile(Long userId) {
		jdbc.update("UPDATE user_skin_profiles SET updated_at = :now WHERE user_id = :userId",
				new MapSqlParameterSource().addValue("userId", userId).addValue("now", Timestamp.from(clock.instant())));
	}

	private static List<Item> filter(List<Item> items, PreferenceType type) {
		return items.stream().filter(item -> item.type() == type).toList();
	}

	public record Item(long ingredientId, String standardName, PreferenceType type, Instant createdAt) {
	}

	public record Preferences(List<Item> preferred, List<Item> avoided) {
	}
}
