package com.aibeauty.api.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.aibeauty.api.product.domain.SkinType;
import com.aibeauty.api.review.importer.ReviewFileParser;
import com.aibeauty.api.review.importer.ReviewFileParser.LineError;
import com.aibeauty.api.review.importer.ReviewFileParser.Result;
import com.aibeauty.api.review.importer.ReviewFileParser.Row;

/** 형식 검사용 입력이며 실제 리뷰 데이터가 아니다 */
class ReviewFileParserTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 2);
	private static final String HEADER = "brand\tproduct\texternal_id\tcontent\trating\tskin_type\twritten_at";

	private static Result parse(String... lines) {
		return ReviewFileParser.parse(String.join("\n", lines), TODAY);
	}

	@Test
	@DisplayName("주석·빈 줄은 건너뛰고, 열 순서와 관계없이 읽는다. 선택 열은 비워도 된다")
	void parsesRows() {
		Result result = parse("\uFEFF# 설명 줄", "", "external_id\tcontent\tproduct\tbrand", "r-1\t본문 하나\t상품A\t브랜드A",
				// 본문의 줄바꿈은 \n 두 글자로 적는다
				"r-2\t첫 줄\\n둘째 줄\t상품A\t브랜드A");

		assertThat(result.errors()).isEmpty();
		assertThat(result.rows()).containsExactly(new Row(4, "브랜드A", "상품A", "r-1", "본문 하나", null, null, null),
				new Row(5, "브랜드A", "상품A", "r-2", "첫 줄\n둘째 줄", null, null, null));
	}

	@Test
	@DisplayName("평점·피부 타입(코드 또는 한글)·작성일을 읽는다")
	void parsesOptionalColumns() {
		Result result = parse(HEADER, "B\tP\tr-1\t본문\t5\t건성\t2026-11-30", "B\tP\tr-2\t본문\t1\tcombination\t");

		assertThat(result.valid()).isTrue();
		assertThat(result.rows().get(0)).extracting(Row::rating, Row::skinType, Row::writtenAt)
			.containsExactly((short) 5, SkinType.DRY, LocalDate.of(2026, 11, 30));
		assertThat(result.rows().get(1).skinType()).isEqualTo(SkinType.COMBINATION);
	}

	@Test
	@DisplayName("행마다 틀린 열을 모두 알려준다")
	void reportsErrors() {
		Result result = parse(HEADER, "\tP\tr-1\t본문\t6\t악건성\t2026-13-01", "B\tP\tr-2\t가\t\t\t2026-12-03",
				"B\tP\t" + "x".repeat(101) + "\t본문\t\t\t");

		assertThat(result.rows()).isEmpty();
		assertThat(result.errors()).extracting(LineError::lineNo, LineError::column)
			.containsExactly(org.assertj.core.groups.Tuple.tuple(2, "brand"), org.assertj.core.groups.Tuple.tuple(2, "rating"),
					org.assertj.core.groups.Tuple.tuple(2, "skin_type"), org.assertj.core.groups.Tuple.tuple(2, "written_at"),
					org.assertj.core.groups.Tuple.tuple(3, "content"), org.assertj.core.groups.Tuple.tuple(3, "written_at"),
					org.assertj.core.groups.Tuple.tuple(4, "external_id"));
	}

	@Test
	@DisplayName("파일 안에서 external_id가 겹치면 오류")
	void duplicateExternalId() {
		Result result = parse(HEADER, "B\tP\tr-1\t본문\t\t\t", "B\tP\tr-1\t다른 본문\t\t\t");

		assertThat(result.errors()).singleElement()
			.extracting(LineError::lineNo, LineError::column)
			.containsExactly(3, "external_id");
	}

	@Test
	@DisplayName("머리글에 필수 열이 없거나, 머리글·리뷰가 없으면 파일 전체 오류")
	void fileErrors() {
		assertThat(parse("brand\tproduct\tcontent", "B\tP\t본문").errors()).singleElement()
			.extracting(LineError::message)
			.asString()
			.contains("external_id");
		assertThat(parse("# 주석만").errors()).singleElement().extracting(LineError::lineNo).isEqualTo(0);
		assertThat(parse(HEADER).errors()).singleElement().extracting(LineError::message).asString().contains("없어요");
	}

	@Test
	@DisplayName("한 번에 등록할 수 있는 행 수를 넘으면 멈춘다")
	void tooManyRows() {
		StringBuilder text = new StringBuilder(HEADER);
		for (int i = 0; i <= ReviewFileParser.MAX_ROWS; i++) {
			text.append("\nB\tP\tr-").append(i).append("\t본문\t\t\t");
		}

		Result result = ReviewFileParser.parse(text.toString(), TODAY);

		assertThat(result.valid()).isFalse();
		assertThat(result.errors()).last().extracting(LineError::message).asString().contains("나눠");
	}
}
