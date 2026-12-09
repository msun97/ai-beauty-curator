package com.aibeauty.api.review.importer;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.aibeauty.api.product.domain.SkinType;

/**
 * 리뷰 일괄 등록 파일(TSV) 해석 (FR-ADM-05). DB를 보지 않고 형식만 검사한다.
 *
 * <pre>
 * # 로 시작하는 줄과 빈 줄은 건너뛴다. 주석이 아닌 첫 줄이 머리글이다 (열 순서는 자유).
 * brand       필수  브랜드명 (상품 등록 파일과 같은 이름)
 * product     필수  상품명
 * external_id 필수  출처 안에서의 리뷰 식별자 (100자 이하, 파일 안에서 겹치면 안 됨)
 * content     필수  리뷰 본문. 줄바꿈은 \n 두 글자로 적는다 (TSV라 실제 줄바꿈·탭은 넣을 수 없음)
 * rating      선택  1~5 정수
 * skin_type   선택  DRY|OILY|COMBINATION|NORMAL 또는 건성|지성|복합성|중성
 * written_at  선택  작성일 yyyy-MM-dd (미래 날짜 불가)
 * </pre>
 */
public final class ReviewFileParser {

	public static final int MAX_ROWS = 10_000;
	public static final int MAX_CONTENT_LENGTH = 5_000;
	public static final int MIN_CONTENT_LENGTH = 2;
	public static final int MAX_EXTERNAL_ID_LENGTH = 100;

	static final List<String> REQUIRED = List.of("brand", "product", "external_id", "content");

	private static final Map<String, SkinType> SKIN_TYPE_NAMES = Map.of("건성", SkinType.DRY, "지성", SkinType.OILY,
			"복합성", SkinType.COMBINATION, "중성", SkinType.NORMAL);

	public record Row(int lineNo, String brand, String product, String externalId, String content, Short rating,
			SkinType skinType, LocalDate writtenAt) {
	}

	/** @param column 오류가 난 열 (파일 전체 오류면 null) */
	public record LineError(int lineNo, String column, String message) {
	}

	public record Result(List<Row> rows, List<LineError> errors) {

		public boolean valid() {
			return errors.isEmpty();
		}
	}

	private ReviewFileParser() {
	}

	/**
	 * @param text 파일 내용 (UTF-8로 읽은 문자열)
	 * @param today 미래 작성일 검사 기준일
	 */
	public static Result parse(String text, LocalDate today) {
		List<Row> rows = new ArrayList<>();
		List<LineError> errors = new ArrayList<>();
		Map<String, Integer> columns = null;
		Set<String> externalIds = new HashSet<>();

		String[] lines = stripBom(text).split("\r?\n", -1);
		for (int i = 0; i < lines.length; i++) {
			int lineNo = i + 1;
			String line = lines[i];
			if (line.isBlank() || line.startsWith("#")) {
				continue;
			}
			String[] cells = line.split("\t", -1);
			if (columns == null) {
				columns = header(cells, lineNo, errors);
				if (columns == null) {
					return new Result(List.of(), errors);
				}
				continue;
			}
			if (rows.size() + countErrorLines(errors) >= MAX_ROWS) {
				errors.add(new LineError(lineNo, null, "한 번에 " + MAX_ROWS + "건까지 등록할 수 있어요. 파일을 나눠 주세요."));
				break;
			}
			Row row = row(cells, columns, lineNo, today, errors);
			if (row == null) {
				continue;
			}
			if (!externalIds.add(row.externalId())) {
				errors.add(new LineError(lineNo, "external_id", "파일 안에 같은 external_id가 이미 있어요: " + row.externalId()));
				continue;
			}
			rows.add(row);
		}
		if (columns == null) {
			errors.add(new LineError(0, null, "머리글 줄이 없어요. 첫 줄에 " + String.join(", ", REQUIRED) + " 열 이름을 적어 주세요."));
		}
		else if (rows.isEmpty() && errors.isEmpty()) {
			errors.add(new LineError(0, null, "등록할 리뷰가 없어요."));
		}
		return new Result(rows, errors);
	}

	private static Map<String, Integer> header(String[] cells, int lineNo, List<LineError> errors) {
		Map<String, Integer> columns = new HashMap<>();
		for (int i = 0; i < cells.length; i++) {
			String name = cells[i].strip().toLowerCase(Locale.ROOT);
			if (!name.isEmpty() && columns.putIfAbsent(name, i) != null) {
				errors.add(new LineError(lineNo, name, "머리글에 같은 열이 두 번 있어요: " + name));
			}
		}
		List<String> missing = REQUIRED.stream().filter(c -> !columns.containsKey(c)).toList();
		if (!missing.isEmpty()) {
			errors.add(new LineError(lineNo, null, "머리글에 필수 열이 없어요: " + String.join(", ", missing)));
		}
		return errors.isEmpty() ? columns : null;
	}

	private static Row row(String[] cells, Map<String, Integer> columns, int lineNo, LocalDate today,
			List<LineError> errors) {
		int before = errors.size();
		String brand = required(cells, columns, "brand", lineNo, errors);
		String product = required(cells, columns, "product", lineNo, errors);
		String externalId = required(cells, columns, "external_id", lineNo, errors);
		if (externalId != null && externalId.length() > MAX_EXTERNAL_ID_LENGTH) {
			errors.add(new LineError(lineNo, "external_id", "external_id는 " + MAX_EXTERNAL_ID_LENGTH + "자 이하로 적어 주세요."));
		}
		String content = required(cells, columns, "content", lineNo, errors);
		if (content != null) {
			content = content.replace("\\n", "\n").strip();
			if (content.length() < MIN_CONTENT_LENGTH || content.length() > MAX_CONTENT_LENGTH) {
				errors.add(new LineError(lineNo, "content",
						"리뷰 본문은 " + MIN_CONTENT_LENGTH + "~" + MAX_CONTENT_LENGTH + "자로 적어 주세요."));
			}
		}
		Short rating = rating(cell(cells, columns, "rating"), lineNo, errors);
		SkinType skinType = skinType(cell(cells, columns, "skin_type"), lineNo, errors);
		LocalDate writtenAt = writtenAt(cell(cells, columns, "written_at"), today, lineNo, errors);
		if (errors.size() > before) {
			return null;
		}
		return new Row(lineNo, brand, product, externalId, content, rating, skinType, writtenAt);
	}

	private static String cell(String[] cells, Map<String, Integer> columns, String column) {
		Integer index = columns.get(column);
		if (index == null || index >= cells.length) {
			return "";
		}
		return cells[index].strip();
	}

	private static String required(String[] cells, Map<String, Integer> columns, String column, int lineNo,
			List<LineError> errors) {
		String value = cell(cells, columns, column);
		if (value.isEmpty()) {
			errors.add(new LineError(lineNo, column, column + " 값이 비어 있어요."));
			return null;
		}
		return value;
	}

	private static Short rating(String value, int lineNo, List<LineError> errors) {
		if (value.isEmpty()) {
			return null;
		}
		try {
			int rating = Integer.parseInt(value);
			if (rating >= 1 && rating <= 5) {
				return (short) rating;
			}
		}
		catch (NumberFormatException e) {
			// 아래에서 같은 오류로 알린다
		}
		errors.add(new LineError(lineNo, "rating", "평점은 1~5 정수로 적어 주세요: " + value));
		return null;
	}

	private static SkinType skinType(String value, int lineNo, List<LineError> errors) {
		if (value.isEmpty()) {
			return null;
		}
		SkinType byName = SKIN_TYPE_NAMES.get(value);
		if (byName != null) {
			return byName;
		}
		try {
			return SkinType.valueOf(value.toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException e) {
			errors.add(new LineError(lineNo, "skin_type", "피부 타입은 " + allowedSkinTypes() + " 중 하나로 적어 주세요: " + value));
			return null;
		}
	}

	private static LocalDate writtenAt(String value, LocalDate today, int lineNo, List<LineError> errors) {
		if (value.isEmpty()) {
			return null;
		}
		try {
			LocalDate date = LocalDate.parse(value);
			if (date.isAfter(today)) {
				errors.add(new LineError(lineNo, "written_at", "작성일이 미래예요: " + value));
				return null;
			}
			return date;
		}
		catch (DateTimeParseException e) {
			errors.add(new LineError(lineNo, "written_at", "작성일은 yyyy-MM-dd 형식으로 적어 주세요: " + value));
			return null;
		}
	}

	private static String allowedSkinTypes() {
		return String.join("·", Arrays.stream(SkinType.values()).map(Enum::name).toList()) + " 또는 "
				+ String.join("·", List.of("건성", "지성", "복합성", "중성"));
	}

	private static int countErrorLines(List<LineError> errors) {
		return (int) errors.stream().map(LineError::lineNo).distinct().count();
	}

	private static String stripBom(String text) {
		return text.startsWith("\uFEFF") ? text.substring(1) : text;
	}
}
