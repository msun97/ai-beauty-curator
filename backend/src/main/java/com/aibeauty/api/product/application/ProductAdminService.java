package com.aibeauty.api.product.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aibeauty.api.global.api.ResPageDTO;
import com.aibeauty.api.global.error.BusinessException;
import com.aibeauty.api.global.error.CommonErrorCode;
import com.aibeauty.api.ingredient.application.IngredientMatcherLoader;
import com.aibeauty.api.ingredient.domain.IngredientListParser;
import com.aibeauty.api.ingredient.domain.IngredientMatcher;
import com.aibeauty.api.product.domain.ProductErrorCode;
import com.aibeauty.api.product.domain.ProductStatus;
import com.aibeauty.api.product.domain.SkinType;

/**
 * 관리자 상품 등록·수정 (FR-ADM-01).
 *
 * <ul>
 * <li>브랜드는 이름으로 찾고, 없으면 새로 만든다.</li>
 * <li>전성분은 쉼표로 나눈 원문을 그대로 저장하고, 표준 성분에 매칭되면 연결한다 (상품 파일 반영과 같은 기준).</li>
 * <li>출처는 "pickly 관리자 등록"(MANUAL)으로 남긴다 (NFR-LEG-02).</li>
 * </ul>
 */
@Service
public class ProductAdminService {

	public static final int MAX_PAGE_SIZE = 50;
	static final String SOURCE_NAME = "pickly 관리자 등록";
	private static final String SOURCE_TERMS = "pickly 운영자가 제조사·판매처 공개 정보를 확인해 직접 입력";
	private static final int MAX_INGREDIENT_NAME = 300;
	private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

	/** 등록·수정 입력 */
	public record Command(String brand, String name, String categoryCode, String description, String imageUrl,
			String volume, Integer price, String ingredients, List<SkinType> skinTypes, List<String> concernCodes,
			String sourceUrl, ProductStatus status) {
	}

	/** 목록 한 줄 */
	public record Summary(long id, String brand, String name, String categoryName, Integer price, String status,
			String imageUrl, int ingredientCount, int matchedCount, Instant updatedAt) {
	}

	/** 전성분 한 줄 (매칭 안 된 줄은 ingredientId가 null) */
	public record IngredientLine(String rawName, Long ingredientId, String standardName) {
	}

	/** 수정 화면용 상세 */
	public record Detail(long id, String brand, String name, String categoryCode, String description, String imageUrl,
			String volume, Integer price, List<IngredientLine> ingredients, List<SkinType> skinTypes,
			List<String> concernCodes, String sourceUrl, String status, Instant updatedAt) {
	}

	private final JdbcTemplate jdbc;
	private final IngredientMatcherLoader matcherLoader;
	private final Clock clock;

	public ProductAdminService(JdbcTemplate jdbc, IngredientMatcherLoader matcherLoader, Clock clock) {
		this.jdbc = jdbc;
		this.matcherLoader = matcherLoader;
		this.clock = clock;
	}

	/** 선택지 한 개 (코드, 화면 이름) */
	public record Option(String code, String name) {
	}

	/** 등록 화면의 선택지 */
	public record Options(List<Option> categories, List<Option> skinTypes, List<Option> concerns) {
	}

	@Transactional(readOnly = true)
	public Options options() {
		return new Options(
				jdbc.query("SELECT code, name FROM categories ORDER BY display_order",
						(rs, i) -> new Option(rs.getString("code"), rs.getString("name"))),
				Arrays.stream(SkinType.values()).map(type -> new Option(type.name(), type.label())).toList(),
				jdbc.query("SELECT code, name FROM skin_concerns ORDER BY display_order",
						(rs, i) -> new Option(rs.getString("code"), rs.getString("name"))));
	}

	/** 최근 수정한 상품부터. query는 상품명·브랜드에 들어간 글자 */
	@Transactional(readOnly = true)
	public ResPageDTO<Summary> list(String query, int page, int size) {
		String like = query == null || query.isBlank() ? null : "%" + query.strip() + "%";
		List<Summary> rows = jdbc.query("""
				SELECT p.id, b.name AS brand, p.name, c.name AS category_name, p.price, p.status, p.image_url, p.updated_at,
				       (SELECT count(*) FROM product_ingredients pi WHERE pi.product_id = p.id) AS ingredient_count,
				       (SELECT count(*) FROM product_ingredients pi
				        WHERE pi.product_id = p.id AND pi.ingredient_id IS NOT NULL) AS matched_count
				FROM products p
				JOIN brands b ON b.id = p.brand_id
				JOIN categories c ON c.id = p.category_id
				WHERE CAST(? AS text) IS NULL OR p.name ILIKE ? OR b.name ILIKE ?
				ORDER BY p.updated_at DESC, p.id DESC
				LIMIT ? OFFSET ?
				""", (rs, i) -> {
			int price = rs.getInt("price");
			Integer nullablePrice = rs.wasNull() ? null : price;
			return new Summary(rs.getLong("id"), rs.getString("brand"), rs.getString("name"),
					rs.getString("category_name"), nullablePrice, rs.getString("status"),
					rs.getString("image_url"), rs.getInt("ingredient_count"), rs.getInt("matched_count"),
					rs.getTimestamp("updated_at").toInstant());
		}, like, like, like, size + 1, (long) page * size);
		boolean hasNext = rows.size() > size;
		return new ResPageDTO<>(hasNext ? rows.subList(0, size) : rows, page, size, hasNext);
	}

	@Transactional(readOnly = true)
	public Detail detail(long productId) {
		List<Detail> found = jdbc.query("""
				SELECT p.id, b.name AS brand, p.name, c.code AS category_code, p.description, p.image_url, p.volume,
				       p.price, p.source_url, p.status, p.updated_at
				FROM products p
				JOIN brands b ON b.id = p.brand_id
				JOIN categories c ON c.id = p.category_id
				WHERE p.id = ?
				""", (rs, i) -> {
			int price = rs.getInt("price");
			Integer nullablePrice = rs.wasNull() ? null : price;
			return new Detail(rs.getLong("id"), rs.getString("brand"), rs.getString("name"),
					rs.getString("category_code"), rs.getString("description"), rs.getString("image_url"),
					rs.getString("volume"), nullablePrice, List.of(), List.of(), List.of(), rs.getString("source_url"),
					rs.getString("status"), rs.getTimestamp("updated_at").toInstant());
		}, productId);
		if (found.isEmpty()) {
			throw new BusinessException(CommonErrorCode.NOT_FOUND, "productId=" + productId);
		}
		Detail base = found.getFirst();
		List<IngredientLine> ingredients = jdbc.query("""
				SELECT pi.raw_name, pi.ingredient_id, i.standard_name
				FROM product_ingredients pi
				LEFT JOIN ingredients i ON i.id = pi.ingredient_id
				WHERE pi.product_id = ?
				ORDER BY pi.display_order
				""", (rs, i) -> {
			long id = rs.getLong("ingredient_id");
			Long ingredientId = rs.wasNull() ? null : id;
			return new IngredientLine(rs.getString("raw_name"), ingredientId, rs.getString("standard_name"));
		}, productId);
		List<SkinType> skinTypes = jdbc.queryForList(
				"SELECT skin_type FROM product_skin_types WHERE product_id = ? ORDER BY skin_type", String.class, productId)
			.stream().map(SkinType::valueOf).toList();
		List<String> concerns = jdbc.queryForList("""
				SELECT sc.code FROM product_concern_tags t JOIN skin_concerns sc ON sc.id = t.concern_id
				WHERE t.product_id = ? ORDER BY sc.display_order
				""", String.class, productId);
		return new Detail(base.id(), base.brand(), base.name(), base.categoryCode(), base.description(),
				base.imageUrl(), base.volume(), base.price(), ingredients, skinTypes, concerns, base.sourceUrl(),
				base.status(), base.updatedAt());
	}

	@Transactional
	public Detail create(Command command) {
		Prepared prepared = prepare(command);
		Timestamp now = Timestamp.from(clock.instant());
		long productId;
		try {
			productId = jdbc.queryForObject("""
					INSERT INTO products (brand_id, category_id, data_source_id, name, description, image_url, volume,
					                      price, price_updated_at, ingredient_status, status, source_url,
					                      source_collected_at, created_at, updated_at)
					VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
					RETURNING id
					""", Long.class, prepared.brandId(), prepared.categoryId(), upsertSource(), command.name().strip(),
					blankToNull(command.description()), blankToNull(command.imageUrl()), blankToNull(command.volume()),
					command.price(), command.price() == null ? null : now, prepared.ingredientStatus(),
					command.status().name(), blankToNull(command.sourceUrl()), today(), now, now);
		}
		catch (DuplicateKeyException e) {
			throw new BusinessException(ProductErrorCode.PRODUCT_DUPLICATE, "brand+name");
		}
		replaceChildren(productId, prepared, command);
		return detail(productId);
	}

	@Transactional
	public Detail update(long productId, Command command) {
		Integer previousPrice = currentPrice(productId);
		Prepared prepared = prepare(command);
		Timestamp now = Timestamp.from(clock.instant());
		boolean priceChanged = !Objects.equals(previousPrice, command.price());
		try {
			jdbc.update("""
					UPDATE products
					SET brand_id = ?, category_id = ?, data_source_id = ?, name = ?, description = ?, image_url = ?,
					    volume = ?, price = ?, price_updated_at = CASE WHEN ? THEN ? ELSE price_updated_at END,
					    ingredient_status = ?, status = ?, source_url = ?, source_collected_at = ?, updated_at = ?
					WHERE id = ?
					""", prepared.brandId(), prepared.categoryId(), upsertSource(), command.name().strip(),
					blankToNull(command.description()), blankToNull(command.imageUrl()), blankToNull(command.volume()),
					command.price(), priceChanged, command.price() == null ? null : now, prepared.ingredientStatus(),
					command.status().name(), blankToNull(command.sourceUrl()), today(), now, productId);
		}
		catch (DuplicateKeyException e) {
			throw new BusinessException(ProductErrorCode.PRODUCT_DUPLICATE, "brand+name");
		}
		replaceChildren(productId, prepared, command);
		return detail(productId);
	}

	// --- 내부 ---------------------------------------------------------------------

	private record Prepared(long brandId, long categoryId, List<String> ingredients, List<Long> concernIds) {

		String ingredientStatus() {
			return ingredients.isEmpty() ? "INCOMPLETE" : "COMPLETE";
		}
	}

	/** 코드 확인과 브랜드 준비. 잘못된 값이 있으면 아무것도 저장하기 전에 실패한다 */
	private Prepared prepare(Command command) {
		Long categoryId = jdbc.query("SELECT id FROM categories WHERE code = ?", (rs, i) -> rs.getLong(1),
				command.categoryCode()).stream().findFirst()
			.orElseThrow(() -> new BusinessException(ProductErrorCode.UNKNOWN_CATEGORY, command.categoryCode()));
		Map<String, Long> concernIds = new HashMap<>();
		jdbc.query("SELECT id, code FROM skin_concerns", rs -> {
			concernIds.put(rs.getString("code"), rs.getLong("id"));
		});
		List<Long> concerns = new ArrayList<>();
		for (String code : command.concernCodes().stream().distinct().toList()) {
			Long id = concernIds.get(code);
			if (id == null) {
				throw new BusinessException(ProductErrorCode.UNKNOWN_CONCERN, code);
			}
			concerns.add(id);
		}
		List<String> ingredients = IngredientListParser.parse(command.ingredients() == null ? "" : command.ingredients());
		if (ingredients.stream().anyMatch(name -> name.length() > MAX_INGREDIENT_NAME)) {
			throw new BusinessException(ProductErrorCode.INGREDIENT_NAME_TOO_LONG);
		}
		long brandId = jdbc.queryForObject("""
				INSERT INTO brands (name) VALUES (?)
				ON CONFLICT (name) DO UPDATE SET name = EXCLUDED.name
				RETURNING id
				""", Long.class, command.brand().strip());
		return new Prepared(brandId, categoryId, ingredients, concerns);
	}

	private void replaceChildren(long productId, Prepared prepared, Command command) {
		IngredientMatcher matcher = matcherLoader.load();
		jdbc.update("DELETE FROM product_ingredients WHERE product_id = ?", productId);
		for (int i = 0; i < prepared.ingredients().size(); i++) {
			String rawName = prepared.ingredients().get(i);
			jdbc.update("INSERT INTO product_ingredients (product_id, display_order, ingredient_id, raw_name) VALUES (?, ?, ?, ?)",
					productId, i + 1, matcher.match(rawName).orElse(null), rawName);
		}
		jdbc.update("DELETE FROM product_skin_types WHERE product_id = ?", productId);
		command.skinTypes().stream().distinct().forEach(type -> jdbc.update(
				"INSERT INTO product_skin_types (product_id, skin_type) VALUES (?, ?)", productId, type.name()));
		jdbc.update("DELETE FROM product_concern_tags WHERE product_id = ?", productId);
		prepared.concernIds().forEach(id -> jdbc.update(
				"INSERT INTO product_concern_tags (product_id, concern_id) VALUES (?, ?)", productId, id));
	}

	private Integer currentPrice(long productId) {
		List<Integer> prices = jdbc.query("SELECT price FROM products WHERE id = ?", (rs, i) -> {
			int price = rs.getInt(1);
			return rs.wasNull() ? null : price;
		}, productId);
		if (prices.isEmpty()) {
			throw new BusinessException(CommonErrorCode.NOT_FOUND, "productId=" + productId);
		}
		return prices.getFirst();
	}

	private long upsertSource() {
		return jdbc.queryForObject("""
				INSERT INTO data_sources (name, source_type, usage_terms) VALUES (?, 'MANUAL', ?)
				ON CONFLICT (name) DO UPDATE SET usage_terms = COALESCE(data_sources.usage_terms, EXCLUDED.usage_terms)
				RETURNING id
				""", Long.class, SOURCE_NAME, SOURCE_TERMS);
	}

	private LocalDate today() {
		return LocalDate.now(clock.withZone(ZONE));
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}
}
