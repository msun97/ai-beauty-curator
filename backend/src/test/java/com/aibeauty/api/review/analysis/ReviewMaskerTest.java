package com.aibeauty.api.review.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.aibeauty.api.review.analysis.ReviewMasker.Masked;

/** 형식 검사용 입력이며 실제 리뷰가 아니다. 번호·주소는 모두 지어낸 형식 예시다. */
class ReviewMaskerTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "문의 abc.d+1@mail.example.com 로|문의 [이메일] 로",
			"주소 https://example.com/a?b=1 참고|주소 [링크] 참고", "www.example.com 참고|[링크] 참고",
			"번호 010-1234-5678 끝|번호 [연락처] 끝", "번호 01012345678 끝|번호 [연락처] 끝", "번호 02 123 4567 끝|번호 [연락처] 끝",
			"번호 +82 10-1234-5678 끝|번호 [연락처] 끝", "값 900101-1234567 끝|값 [주민번호] 끝",
			"값 123-456789-01-234 끝|값 [번호] 끝", "값 1234567890123 끝|값 [번호] 끝", "글쓴이 @some_id 끝|글쓴이 [아이디] 끝" })
	@DisplayName("형식이 뚜렷한 개인정보는 표시 문자로 바꾼다")
	void masks(String input, String expected) {
		assertThat(ReviewMasker.mask(input)).isEqualTo(new Masked(expected, false, null));
	}

	@Test
	@DisplayName("개인정보가 없으면 그대로 둔다 (짧은 숫자·용량·날짜 포함)")
	void keepsPlainText() {
		String text = "본문 50ml 2개, 3주 사용, 2026-11-30, 4.5점";

		assertThat(ReviewMasker.mask(text).text()).isEqualTo(text);
	}

	@ParameterizedTest
	@ValueSource(strings = { "번호 1 2 3 4 5 6 7 8 9 0 끝", "번호 1234.5678.90 끝", "카톡 아이디 남겨요", "오픈채팅 주세요", "ID: something",
			"연락 주세요" })
	@DisplayName("가리고도 긴 숫자가 남거나 연락처를 남기는 문구가 있으면 분석에서 뺀다")
	void excludes(String input) {
		Masked masked = ReviewMasker.mask(input);

		assertThat(masked.excluded()).isTrue();
		assertThat(masked.text()).isNull();
		assertThat(masked.excludeReason()).isNotBlank();
	}
}
